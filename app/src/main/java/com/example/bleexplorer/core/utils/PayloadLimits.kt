package com.example.bleexplorer.core.utils

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.data.model.WriteType

/**
 * Calculates how many bytes a single GATT write can carry.
 *
 * An ATT_MTU of N leaves N − 3 bytes for the value of a Write Request/Command, because the
 * ATT opcode (1 byte) and attribute handle (2 bytes) share the PDU. Android transparently
 * turns a *write with response* that exceeds MTU − 3 into a "long write" (Prepare/Execute
 * Write queue), so those are limited by the 512-byte maximum attribute length instead.
 * *Write without response* has no such fallback, so it is hard-limited to MTU − 3.
 */
object PayloadLimits {
    /** Default ATT MTU before any negotiation (Bluetooth Core spec). */
    const val DEFAULT_MTU = 23

    /** Largest MTU Android will request (Android caps at 517). */
    const val MAX_MTU = 517

    /** Maximum length of an attribute value (Bluetooth Core spec, Vol 3, Part F, 3.2.9). */
    const val MAX_ATTRIBUTE_LENGTH = 512

    /** Bytes of ATT header in a write/notification PDU (opcode + handle). */
    const val ATT_HEADER = 3

    /**
     * Returns the largest value that fits in one packet at [mtu].
     *
     * @param mtu negotiated ATT MTU.
     * @return MTU − 3, never less than 20.
     */
    fun packetPayload(mtu: Int): Int = (mtu - ATT_HEADER).coerceAtLeast(DEFAULT_MTU - ATT_HEADER)

    /**
     * Returns the largest value that can be written with [writeType] at [mtu].
     *
     * @param mtu negotiated ATT MTU.
     * @param writeType with or without response.
     * @return maximum number of value bytes accepted by one write call.
     */
    fun maxWriteLength(mtu: Int, writeType: WriteType): Int = when (writeType) {
        WriteType.WITH_RESPONSE -> MAX_ATTRIBUTE_LENGTH
        WriteType.WITHOUT_RESPONSE -> packetPayload(mtu)
    }

    /**
     * Validates that [size] bytes can be written in one operation; never truncates.
     *
     * @param size payload length.
     * @param mtu negotiated ATT MTU.
     * @param writeType with or without response.
     * @return success, or [BleException.InvalidPayload] explaining the limit.
     */
    fun validate(size: Int, mtu: Int, writeType: WriteType): Result<Unit> {
        val max = maxWriteLength(mtu, writeType)
        return when {
            size == 0 -> Result.failure(BleException.InvalidPayload("Payload is empty"))
            size > max -> Result.failure(
                BleException.InvalidPayload(
                    "Payload is $size bytes but ${writeType.label} allows at most $max bytes at MTU $mtu",
                ),
            )

            else -> Result.success(Unit)
        }
    }

    /**
     * Splits [data] into packets of at most [packetSize] bytes, preserving order.
     *
     * Used by the UART terminal to send messages that are longer than one packet.
     *
     * @param data the full message.
     * @param packetSize maximum bytes per packet, must be positive.
     * @return the chunks; an empty list for empty input.
     */
    fun chunk(data: ByteArray, packetSize: Int): List<ByteArray> {
        require(packetSize > 0) { "packetSize must be positive" }
        return (data.indices step packetSize).map { start ->
            data.copyOfRange(start, minOf(start + packetSize, data.size))
        }
    }
}
