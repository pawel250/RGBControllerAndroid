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

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val viewModel: RgbViewModel by viewModels()

    private val connectPermissions =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            emptyArray()
        }

    private val scanPermissions =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectPermissions
        } else {
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
        }

    private val requestConnect =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasAll(connectPermissions)) powerOn()
            else viewModel.showMessage(R.string.permission_denied)
        }

    private val requestScan =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasAll(scanPermissions)) viewModel.startScan()
            else viewModel.showMessage(R.string.location_denied)
        }

    private val requestEnable =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) viewModel.powerOn()
            else viewModel.showMessage(R.string.bt_not_enabled)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RgbTheme {
                RgbScreen(viewModel, onPowerOn = ::powerOn, onScan = ::scan)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onEnterForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onEnterBackground()
    }

    private fun powerOn() {
        when {
            !viewModel.isBluetoothAvailable -> viewModel.showMessage(R.string.bt_not_available)
            !hasAll(connectPermissions) -> requestConnect.launch(connectPermissions)
            !viewModel.isBluetoothEnabled ->
                requestEnable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> viewModel.powerOn()
        }
    }

    private fun scan() {
        if (hasAll(scanPermissions)) viewModel.startScan() else requestScan.launch(scanPermissions)
    }

    private fun hasAll(permissions: Array<String>) = permissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }
}
