package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.nordic.NordicUuidRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.UUID

/** Tests for raw advertisement parsing and device classification. */
class BleAdvertisementParserTest {

    private val parser = BleAdvertisementParser()

    /** Builds one AD structure. */
    private fun ad(type: Int, vararg data: Int) = byteArrayOf((data.size + 1).toByte(), type.toByte()) + data.map { it.toByte() }.toByteArray()

    /** Encodes a 128-bit UUID little-endian, as sent over the air. */
    private fun uuid128LE(uuid: UUID): IntArray {
        val buffer = ByteBuffer.allocate(16).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits)
        return buffer.array().reversedArray().map { it.toInt() and 0xFF }.toIntArray()
    }

    /** Verifies: parses flags name tx power and 16-bit services. */
    @Test
    fun `parses flags name tx power and 16-bit services`() {
        val record = ad(0x01, 0x06) + ad(0x09, 'H'.code, 'R'.code) + ad(0x0A, 0xF4) + ad(0x03, 0x0D, 0x18, 0x0F, 0x18)
        val adv = parser.parse(record)
        assertEquals(0x06, adv.flags)
        assertEquals("HR", adv.localName)
        assertEquals(-12, adv.txPowerLevel)
        assertEquals(listOf(BleConstants.uuid16(0x180D), BleConstants.uuid16(0x180F)), adv.serviceUuids)
        assertEquals(AdvertisedDeviceType.HEART_RATE, adv.deviceType)
    }

    /** Verifies: parses 128-bit nus uuid and identifies nordic uart device. */
    @Test
    fun `parses 128-bit nus uuid and identifies nordic uart device`() {
        val record = ad(0x07, *uuid128LE(NordicUuidRegistry.NUS_SERVICE))
        val adv = parser.parse(record)
        assertEquals(listOf(NordicUuidRegistry.NUS_SERVICE), adv.serviceUuids)
        assertEquals(AdvertisedDeviceType.NORDIC_UART, adv.deviceType)
        assertTrue(adv.isNordic)
    }

    /** Verifies: nordic company id in manufacturer data is nordic evidence. */
    @Test
    fun `nordic company id in manufacturer data is nordic evidence`() {
        val adv = parser.parse(ad(0xFF, 0x59, 0x00, 0x01, 0x02))
        assertTrue(adv.isNordic)
        assertArrayEquals(byteArrayOf(0x01, 0x02), adv.manufacturerData[0x0059])
        assertEquals(AdvertisedDeviceType.NORDIC, adv.deviceType)
    }

    /** Verifies: a nordic-sounding name alone is not nordic evidence. */
    @Test
    fun `a nordic-sounding name alone is not nordic evidence`() {
        val adv = parser.parse(ad(0x09, *"Nordic_UART nRF52".map { it.code }.toIntArray()))
        assertFalse(adv.isNordic)
        assertEquals(AdvertisedDeviceType.UNKNOWN, adv.deviceType)
    }

    /** Verifies: identifies ibeacon from apple manufacturer data. */
    @Test
    fun `identifies ibeacon from apple manufacturer data`() {
        val payload = intArrayOf(0x4C, 0x00, 0x02, 0x15) + IntArray(21) { 0x11 }
        assertEquals(AdvertisedDeviceType.IBEACON, parser.parse(ad(0xFF, *payload)).deviceType)
    }

    /** Verifies: parses service data. */
    @Test
    fun `parses service data`() {
        val adv = parser.parse(ad(0x16, 0xAA, 0xFE, 0x10, 0x00))
        assertArrayEquals(byteArrayOf(0x10, 0x00), adv.serviceData[BleConstants.uuid16(0xFEAA)])
        assertEquals(AdvertisedDeviceType.EDDYSTONE, adv.deviceType)
    }

    /** Verifies: malformed trailing structure keeps earlier fields. */
    @Test
    fun `malformed trailing structure keeps earlier fields`() {
        val record = ad(0x09, 'A'.code) + byteArrayOf(0x10, 0xFF.toByte(), 0x01)
        val adv = parser.parse(record)
        assertEquals("A", adv.localName)
        assertTrue(adv.manufacturerData.isEmpty())
    }

    /** Verifies: empty record yields unknown unnamed device. */
    @Test
    fun `empty record yields unknown unnamed device`() {
        val adv = parser.parse(ByteArray(0))
        assertNull(adv.localName)
        assertEquals(AdvertisedDeviceType.UNKNOWN, adv.deviceType)
    }
}
