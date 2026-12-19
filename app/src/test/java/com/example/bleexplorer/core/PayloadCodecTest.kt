package com.example.bleexplorer.core

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.extensions.toHexString
import com.example.bleexplorer.core.extensions.toPrintableAscii
import com.example.bleexplorer.core.extensions.toUtf8OrNull
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.WriteType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for hex/ASCII/UTF-8 conversion and MTU payload limits. */
class PayloadCodecTest {

    /** Verifies: hex input accepts separators and 0x prefixes. */
    @Test
    fun `hex input accepts separators and 0x prefixes`() {
        val bytes = PayloadCodec.parseHex("0x01 02:ff-A0,0B").getOrThrow()
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0xFF.toByte(), 0xA0.toByte(), 0x0B), bytes)
    }

    /** Verifies: odd number of hex digits is rejected. */
    @Test
    fun `odd number of hex digits is rejected`() {
        val error = PayloadCodec.parseHex("ABC").exceptionOrNull()
        assertTrue(error is BleException.InvalidPayload)
        assertTrue(error!!.message!!.contains("even"))
    }

    /** Verifies: non hex characters are rejected with the offending character. */
    @Test
    fun `non hex characters are rejected with the offending character`() {
        val error = PayloadCodec.parseHex("0G").exceptionOrNull()
        assertTrue(error!!.message!!.contains("'G'"))
    }

    /** Verifies: empty hex input is rejected. */
    @Test
    fun `empty hex input is rejected`() {
        assertTrue(PayloadCodec.parseHex("  ").isFailure)
    }

    /** Verifies: ascii input rejects non ascii characters instead of replacing them. */
    @Test
    fun `ascii input rejects non ascii characters instead of replacing them`() {
        assertTrue(PayloadCodec.encode("héllo", DataFormat.ASCII).isFailure)
        assertArrayEquals("hi".toByteArray(), PayloadCodec.encode("hi", DataFormat.ASCII).getOrThrow())
    }

    /** Verifies: utf8 input encodes multibyte characters. */
    @Test
    fun `utf8 input encodes multibyte characters`() {
        assertEquals(3, PayloadCodec.encode("€", DataFormat.UTF8).getOrThrow().size)
    }

    /** Verifies: decoding shows hex ascii and strict utf8. */
    @Test
    fun `decoding shows hex ascii and strict utf8`() {
        val bytes = byteArrayOf(0x48, 0x69, 0x00)
        assertEquals("48 69 00", bytes.toHexString())
        assertEquals("Hi.", bytes.toPrintableAscii())
        assertNull(byteArrayOf(0xC3.toByte()).toUtf8OrNull())
        assertTrue(PayloadCodec.decode(byteArrayOf(0xC3.toByte()), DataFormat.UTF8).startsWith("⚠"))
    }

    /** Verifies: write without response is limited to mtu minus three. */
    @Test
    fun `write without response is limited to mtu minus three`() {
        assertEquals(20, PayloadLimits.maxWriteLength(23, WriteType.WITHOUT_RESPONSE))
        assertEquals(244, PayloadLimits.maxWriteLength(247, WriteType.WITHOUT_RESPONSE))
        assertTrue(PayloadLimits.validate(21, 23, WriteType.WITHOUT_RESPONSE).isFailure)
        assertTrue(PayloadLimits.validate(20, 23, WriteType.WITHOUT_RESPONSE).isSuccess)
    }

    /** Verifies: write with response may use long writes up to 512 bytes. */
    @Test
    fun `write with response may use long writes up to 512 bytes`() {
        assertTrue(PayloadLimits.validate(512, 23, WriteType.WITH_RESPONSE).isSuccess)
        assertTrue(PayloadLimits.validate(513, 517, WriteType.WITH_RESPONSE).isFailure)
    }

    /** Verifies: chunking preserves every byte in order. */
    @Test
    fun `chunking preserves every byte in order`() {
        val data = ByteArray(45) { it.toByte() }
        val chunks = PayloadLimits.chunk(data, 20)
        assertEquals(listOf(20, 20, 5), chunks.map { it.size })
        assertArrayEquals(data, chunks.reduce { a, b -> a + b })
    }
}
