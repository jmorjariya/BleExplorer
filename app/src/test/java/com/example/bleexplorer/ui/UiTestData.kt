package com.example.bleexplorer.ui

import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.BleAdvertisement
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.presentation.permissions.BlePermissionController

/** Shared fixtures for Compose UI tests. */
object UiTestData {
    /** Permission controller in a fixed state. */
    fun permissions(status: PermissionStatus = PermissionStatus.GRANTED, onRequest: () -> Unit = {}) =
        BlePermissionController(status, onRequest, {})

    /** A scanned device. */
    fun device(address: String, name: String?, rssi: Int = -60) = BleDevice(
        address = address,
        name = name,
        rssi = rssi,
        advertisement = BleAdvertisement(),
        isConnectable = true,
        firstSeenMillis = 0,
        lastSeenMillis = 0,
    )
}
