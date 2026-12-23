package com.example.bleexplorer.core.utils

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.extensions.toHexString
import com.example.bleexplorer.core.extensions.toPrintableAscii
import com.example.bleexplorer.core.extensions.toUtf8OrNull

/** How bytes are typed by the user and displayed back. */
enum class DataFormat(val label: String) {
    HEX("HEX"),
    ASCII("ASCII"),
    UTF8("UTF-8"),
}

/**
 * Converts between user-entered text and raw BLE payload bytes.
 *
 * Encoding is strict: invalid input produces a [BleException.InvalidPayload] rather than
 * being silently fixed up, so the user always knows exactly which bytes will be sent.
 */
object PayloadCodec {

    /**
     * Encodes user input into bytes according to [format].
     *
     * - HEX accepts pairs of hex digits, optionally separated by spaces, commas, colons or
     *   dashes and optionally prefixed with `0x`. An odd number of digits is rejected.
     * - ASCII rejects any character outside 7-bit ASCII instead of replacing it.
     * - UTF-8 encodes the text as-is.
     *
     * @param input the text typed by the user.
     * @param format how to interpret [input].
     * @return the encoded bytes wrapped in [Result]; failure holds [BleException.InvalidPayload].
     */
    fun encode(input: String, format: DataFormat): Result<ByteArray> = when (format) {
        DataFormat.HEX -> parseHex(input)
        DataFormat.ASCII -> encodeAscii(input)
        DataFormat.UTF8 -> Result.success(input.toByteArray(Charsets.UTF_8))
    }

    /**
     * Formats bytes for display in the requested [format].
     *
     * @param bytes raw payload.
     * @param format display format.
     * @return display text; for UTF-8 data that is not valid UTF-8 a marker plus the hex dump.
     */
    fun decode(bytes: ByteArray, format: DataFormat): String = when (format) {
        DataFormat.HEX -> bytes.toHexString()
        DataFormat.ASCII -> bytes.toPrintableAscii()
        DataFormat.UTF8 -> bytes.toUtf8OrNull() ?: "⚠ not valid UTF-8 · ${bytes.toHexString()}"
    }

    /**
     * Parses a hex string such as `"0x01 02:FF"` into bytes.
     *
     * @param input the hex text.
     * @return the bytes, or a failure describing the first problem found.
     */
    fun parseHex(input: String): Result<ByteArray> {
        val cleaned = input
            .replace(Regex("0[xX]"), "")
            .replace(Regex("[\\s,:\\-]"), "")
        if (cleaned.isEmpty()) {
            return Result.failure(BleException.InvalidPayload("Enter at least one hex byte"))
        }
        val invalid = cleaned.firstOrNull { it.digitToIntOrNull(16) == null }
        if (invalid != null) {
            return Result.failure(BleException.InvalidPayload("'$invalid' is not a hex digit"))
        }
        if (cleaned.length % 2 != 0) {
            return Result.failure(
                BleException.InvalidPayload("Hex input needs an even number of digits (got ${cleaned.length})"),
            )
        }
        return Result.success(ByteArray(cleaned.length / 2) { i ->
            cleaned.substring(
                i * 2,
                i * 2 + 2
            ).toInt(16).toByte()
        })
    }

    /**
     * Encodes 7-bit ASCII text, refusing non-ASCII characters.
     *
     * @param input text to encode.
     * @return the bytes or a failure naming the first non-ASCII character.
     */
    private fun encodeAscii(input: String): Result<ByteArray> {
        val bad = input.firstOrNull { it.code > 0x7F }
        return if (bad != null) {
            Result.failure(BleException.InvalidPayload("'$bad' is not an ASCII character; use UTF-8 mode"))
        } else {
            Result.success(input.toByteArray(Charsets.US_ASCII))
        }
    }
}
