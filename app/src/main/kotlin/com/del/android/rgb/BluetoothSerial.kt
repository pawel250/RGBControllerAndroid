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
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val name: String) : ConnectionState
    data class Connected(val name: String) : ConnectionState
}

/**
 * Połączenie Bluetooth SPP. Metody publiczne wywołuj z głównego wątku, na którym
 * musi też działać [scope]; samo wejście/wyjście odbywa się w Dispatchers.IO.
 *
 * @param onFailure połączenie nie powstało (`false`) lub zostało zerwane (`true`)
 */
@SuppressLint("MissingPermission") // uprawnienia sprawdza MainActivity
class BluetoothSerial(
    private val adapter: BluetoothAdapter,
    private val scope: CoroutineScope,
    private val onFailure: (wasConnected: Boolean) -> Unit,
) {
    private class Session(val socket: BluetoothSocket) {
        // Liczy się tylko najnowszy kolor, więc zaległe ramki są pomijane.
        val frames = Channel<ByteArray>(Channel.CONFLATED)
    }

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var session: Session? = null
    private var job: Job? = null

    /** Łączy się i po nawiązaniu połączenia wysyła [firstFrame] albo nowszą ramkę. */
    fun connect(device: BluetoothDevice, firstFrame: ByteArray) {
        disconnect()
        val name = device.name ?: device.address
        val socket = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID)
        } catch (_: IOException) {
            onFailure(false)
            return
        }
        val current = Session(socket)
        current.frames.trySend(firstFrame)
        session = current
        _state.value = ConnectionState.Connecting(name)
        val previous = job
        job = scope.launch {
            previous?.join() // moduł obsługuje jedno połączenie naraz
            run(current, name)
        }
    }

    fun send(frame: ByteArray) {
        session?.frames?.trySend(frame)
    }

    /** Rozłącza, wcześniej wysyłając ostatnią oczekującą ramkę. */
    fun disconnect() {
        val current = session ?: return
        val connected = _state.value is ConnectionState.Connected
        session = null
        _state.value = ConnectionState.Disconnected
        current.frames.close()
        if (!connected) current.socket.closeQuietly() // przerywa blokujące connect()
    }

    private suspend fun run(current: Session, name: String) {
        var wasConnected = false
        try {
            withContext(Dispatchers.IO) {
                adapter.cancelDiscovery() // skanowanie spowalnia łączenie
                current.socket.connect()
            }
            if (session !== current) return
            wasConnected = true
            _state.value = ConnectionState.Connected(name)
            withContext(Dispatchers.IO) { transfer(current) }
        } catch (_: IOException) {
            if (session === current) {
                session = null
                _state.value = ConnectionState.Disconnected
                onFailure(wasConnected)
            }
        } finally {
            current.socket.closeQuietly()
        }
    }

    private suspend fun transfer(current: Session) = coroutineScope {
        launch {
            try {
                val output = current.socket.outputStream
                for (frame in current.frames) {
                    output.write(frame)
                    output.flush()
                }
                delay(FLUSH_DELAY_MS) // close() mogłoby porzucić dane w buforze
            } finally {
                current.socket.closeQuietly() // odblokowuje read() poniżej
            }
        }
        // Dane ze sterownika są nieistotne, ale odczyt wykrywa zerwanie połączenia.
        val input = current.socket.inputStream
        val buffer = ByteArray(256)
        while (true) {
            if (input.read(buffer) < 0) throw IOException("Koniec strumienia")
        }
    }

    private fun BluetoothSocket.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
        }
    }

    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val FLUSH_DELAY_MS = 300L
    }
}
