/*
 * Copyright 2015 Paweł Domagalski
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, see <https://www.gnu.org/licenses/>.
 */
package com.del.android.rgb

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

data class DeviceItem(val name: String?, val address: String)

data class DevicePickerState(
    val paired: List<DeviceItem>,
    val found: List<DeviceItem> = emptyList(),
    val scanning: Boolean = false,
    val scanned: Boolean = false,
)

data class UiState(
    val channels: List<ChannelColor> = List(2) { ChannelColor.of(hue = 90f, bar = 0.5f) },
    val activeChannel: Int = 0,
    val powerOn: Boolean = false,
    val autoColor: Boolean = false,
    /** Różne od null, gdy widoczne jest okno wyboru urządzenia. */
    val picker: DevicePickerState? = null,
) {
    val activeColor get() = channels[activeChannel]
}

@SuppressLint("MissingPermission") // uprawnienia sprawdza MainActivity
class RgbViewModel(application: Application) : AndroidViewModel(application) {

    private val adapter: BluetoothAdapter? =
        application.getSystemService(BluetoothManager::class.java)?.adapter

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val serial = adapter?.let {
        BluetoothSerial(it, viewModelScope) { wasConnected ->
            _ui.update { state -> state.copy(powerOn = false) }
            showMessage(if (wasConnected) R.string.connection_lost else R.string.unable_to_connect)
        }
    }
    val connection: StateFlow<ConnectionState> =
        serial?.state ?: MutableStateFlow(ConnectionState.Disconnected)

    private var lastAddress: String? = null

    val isBluetoothAvailable get() = adapter != null
    val isBluetoothEnabled get() = adapter?.isEnabled == true

    fun showMessage(@StringRes message: Int) {
        _messages.trySend(message)
    }

    // --- Kolory ---

    fun selectChannel(index: Int) = _ui.update { it.copy(activeChannel = index) }

    fun setHue(hue: Float) = updateColor { it.withHue(hue) }

    fun setBar(bar: Float) = updateColor { it.withBar(bar) }

    fun setRgb(rgb: Rgb) = updateColor { it.withRgb(rgb) }

    /** Kopiuje kolor kanału 1 do aktywnego kanału (dotknięcie środka koła). */
    fun copyFromChannel1() {
        val source = _ui.value.channels[0]
        updateColor { source }
    }

    fun setAutoColor(enabled: Boolean) {
        _ui.update { it.copy(autoColor = enabled) }
        sendFrame()
    }

    private fun updateColor(change: (ChannelColor) -> ChannelColor) {
        val before = _ui.value
        val after = before.copy(
            channels = before.channels.mapIndexed { i, color ->
                if (i == before.activeChannel) change(color) else color
            },
        )
        _ui.value = after
        if (after.activeColor.rgb != before.activeColor.rgb) sendFrame()
    }

    // --- Zasilanie i połączenie ---

    /** Wymaga nadanych uprawnień i włączonego Bluetooth. */
    fun powerOn() {
        val paired = adapter?.bondedDevices.orEmpty()
        val controllerName = getApplication<Application>().getString(R.string.controller_device_name)
        val controller = paired.firstOrNull { it.name == controllerName }
        if (controller != null) {
            connect(controller.address)
        } else {
            _ui.update { it.copy(picker = DevicePickerState(paired.map(::toItem))) }
        }
    }

    fun powerOff() {
        _ui.update { it.copy(powerOn = false) }
        sendFrame()
        serial?.disconnect()
    }

    fun onDevicePicked(address: String) {
        closePicker()
        connect(address)
    }

    private fun connect(address: String) {
        val device = adapter?.getRemoteDevice(address) ?: return
        lastAddress = address
        _ui.update { it.copy(powerOn = true) }
        serial?.connect(device, currentFrame())
    }

    fun onEnterForeground() {
        val address = lastAddress
        if (!_ui.value.powerOn || address == null) return
        if (connection.value != ConnectionState.Disconnected) return
        if (isBluetoothEnabled) connect(address) else _ui.update { it.copy(powerOn = false) }
    }

    /** W tle zwalniamy moduł, bo obsługuje tylko jednego klienta. Diody świecą dalej. */
    fun onEnterBackground() {
        stopScan()
        serial?.disconnect()
    }

    private fun currentFrame() = with(_ui.value) {
        LedFrame.build(channels[0].rgb, channels[1].rgb, powerOn, autoColor)
    }

    private fun sendFrame() {
        serial?.send(currentFrame())
    }

    // --- Skanowanie ---

    private var receiverRegistered = false
    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java,
                    ) ?: return
                    if (device.bondState != BluetoothDevice.BOND_BONDED) addFound(toItem(device))
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> stopScan()
            }
        }
    }

    fun startScan() {
        if (_ui.value.picker == null || receiverRegistered) return
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        // To chronione rozgłoszenia systemowe, inne aplikacje nie mogą ich podrobić.
        ContextCompat.registerReceiver(
            getApplication(), scanReceiver, filter, ContextCompat.RECEIVER_EXPORTED,
        )
        receiverRegistered = true
        if (adapter?.startDiscovery() == true) {
            updatePicker { it.copy(found = emptyList(), scanning = true, scanned = true) }
        } else {
            stopScan()
            showMessage(R.string.scan_failed)
        }
    }

    fun closePicker() {
        stopScan()
        _ui.update { it.copy(picker = null) }
    }

    private fun stopScan() {
        if (!receiverRegistered) return
        receiverRegistered = false
        getApplication<Application>().unregisterReceiver(scanReceiver)
        adapter?.cancelDiscovery()
        updatePicker { it.copy(scanning = false) }
    }

    private fun addFound(item: DeviceItem) = updatePicker { picker ->
        // Nazwa bywa znana dopiero w kolejnym rozgłoszeniu o tym samym urządzeniu.
        picker.copy(found = picker.found.filterNot { it.address == item.address } + item)
    }

    private fun updatePicker(change: (DevicePickerState) -> DevicePickerState) =
        _ui.update { it.copy(picker = it.picker?.let(change)) }

    private fun toItem(device: BluetoothDevice) = DeviceItem(device.name, device.address)

    override fun onCleared() {
        stopScan()
        serial?.disconnect()
    }
}
