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

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun RgbTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun RgbScreen(viewModel: RgbViewModel, onPowerOn: () -> Unit, onScan: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, resources) {
        viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text(connection.label(), style = MaterialTheme.typography.bodyMedium)

            ColorWheel(
                hue = ui.activeColor.hue,
                channel1 = ui.channels[0].rgb,
                channel2 = ui.channels[1].rgb,
                onHueChange = viewModel::setHue,
                onCenterClick = viewModel::copyFromChannel1,
                modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
            )
            SaturationValueBar(
                color = ui.activeColor,
                onBarChange = viewModel::setBar,
                modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
            )
            RgbFields(ui.activeColor.rgb, viewModel::setRgb)

            SingleChoiceSegmentedButtonRow {
                listOf(R.string.channel_1, R.string.channel_2).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = ui.activeChannel == index,
                        onClick = { viewModel.selectChannel(index) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(stringResource(label)) }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.auto_color))
                Switch(checked = ui.autoColor, onCheckedChange = viewModel::setAutoColor)
                Button(onClick = { if (ui.powerOn) viewModel.powerOff() else onPowerOn() }) {
                    Text(stringResource(if (ui.powerOn) R.string.power_off else R.string.power_on))
                }
            }
        }
    }

    ui.picker?.let { picker ->
        DevicePicker(picker, viewModel::onDevicePicked, onScan, viewModel::closePicker)
    }
}

@Composable
private fun ConnectionState.label() = when (this) {
    is ConnectionState.Connected -> stringResource(R.string.status_connected, name)
    is ConnectionState.Connecting -> stringResource(R.string.status_connecting, name)
    ConnectionState.Disconnected -> stringResource(R.string.status_disconnected)
}

@Composable
private fun RgbFields(rgb: Rgb, onChange: (Rgb) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ComponentField("R", rgb.r) { onChange(rgb.copy(r = it)) }
        ComponentField("G", rgb.g) { onChange(rgb.copy(g = it)) }
        ComponentField("B", rgb.b) { onChange(rgb.copy(b = it)) }
    }
}

/** Pole 0..255, zatwierdzane klawiszem "Gotowe" lub wyjściem z pola. */
@Composable
private fun ComponentField(label: String, value: Int, onCommit: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = text,
        onValueChange = { input -> text = input.filter { it in '0'..'9' }.take(3) },
        modifier = Modifier
            .widthIn(max = 88.dp)
            .onFocusChanged {
                if (focused && !it.isFocused) {
                    val newValue = text.toIntOrNull()?.coerceAtMost(255) ?: value
                    text = newValue.toString()
                    if (newValue != value) onCommit(newValue)
                }
                focused = it.isFocused
            },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
    )
}

@Composable
private fun DevicePicker(
    state: DevicePickerState,
    onPick: (String) -> Unit,
    onScan: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.select_device)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                item { SectionTitle(stringResource(R.string.paired_devices)) }
                if (state.paired.isEmpty()) item { Text(stringResource(R.string.none_paired)) }
                items(state.paired) { DeviceRow(it, onPick) }

                if (state.scanned) {
                    item { SectionTitle(stringResource(R.string.other_devices)) }
                    items(state.found) { DeviceRow(it, onPick) }
                    if (state.scanning) {
                        item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
                    } else if (state.found.isEmpty()) {
                        item { Text(stringResource(R.string.none_found)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onScan, enabled = !state.scanning) {
                Text(stringResource(if (state.scanning) R.string.scanning else R.string.scan))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 12.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun DeviceRow(device: DeviceItem, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onPick(device.address) }
            .padding(vertical = 8.dp),
    ) {
        Text(device.name ?: device.address, style = MaterialTheme.typography.bodyLarge)
        if (device.name != null) Text(device.address, style = MaterialTheme.typography.bodySmall)
    }
}
