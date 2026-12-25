package com.example.bleexplorer.core

import com.example.bleexplorer.core.constants.BleConstants
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

/** How UUIDs are shown to the user. */
class BleConstantsTest {

    private val service = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    private val characteristic = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    private val serial = UUID.fromString("49535343-FE7D-4AE5-8FA9-9FAFD205E455")
    private val serialInput = UUID.fromString("49535343-8841-43F4-A8D4-ECBE34729BB3")

    /** Verifies: the first group is enough for UUIDs that differ there. */
    @Test
    fun `uuids are abbreviated to their first group`() {
        val short = BleConstants.abbreviate(listOf(service, characteristic))

        assertEquals(mapOf(service to "6E400001", characteristic to "6E400002"), short)
    }

    /** Verifies: UUIDs that start alike keep as many groups as it takes, and the others stay short. */
    @Test
    fun `uuids that start alike keep the group that tells them apart`() {
        val short = BleConstants.abbreviate(listOf(serial, serialInput, service))

        assertEquals(
            mapOf(serial to "49535343-FE7D", serialInput to "49535343-8841", service to "6E400001"),
            short,
        )
    }

    /** Verifies: assigned numbers stay as they are, and a UUID may occur twice. */
    @Test
    fun `assigned numbers are not abbreviated`() {
        val battery = BleConstants.uuid16(0x180F)

        assertEquals(mapOf(battery to "0x180F"), BleConstants.abbreviate(listOf(battery, battery)))
    }
}
