package com.example.bleexplorer.core

import android.Manifest
import com.example.bleexplorer.core.permissions.BlePermissions
import com.example.bleexplorer.core.permissions.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Tests for version-specific permission selection and status evaluation. */
class BlePermissionsTest {

    /** Verifies: android 12 and above needs scan and connect but never location. */
    @Test
    fun `android 12 and above needs scan and connect but never location`() {
        val required = BlePermissions.required(31)
        assertEquals(listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT), required)
        assertFalse(required.contains(Manifest.permission.ACCESS_FINE_LOCATION))
        assertFalse(required.contains(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    }

    /** Verifies: android 11 and below needs fine location only. */
    @Test
    fun `android 11 and below needs fine location only`() {
        assertEquals(listOf(Manifest.permission.ACCESS_FINE_LOCATION), BlePermissions.required(30))
        assertEquals(listOf(Manifest.permission.ACCESS_FINE_LOCATION), BlePermissions.required(26))
        assertEquals(null, BlePermissions.connectPermission(30))
    }

    /** Verifies: status evaluation distinguishes denied from permanently denied. */
    @Test
    fun `status evaluation distinguishes denied from permanently denied`() {
        assertEquals(PermissionStatus.GRANTED, BlePermissions.evaluate(true, false, true))
        assertEquals(PermissionStatus.NOT_REQUESTED, BlePermissions.evaluate(false, false, false))
        assertEquals(PermissionStatus.DENIED, BlePermissions.evaluate(false, true, true))
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, BlePermissions.evaluate(false, false, true))
    }
}
