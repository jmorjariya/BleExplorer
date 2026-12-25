package com.example.bleexplorer.core.extensions

/**
 * Formats bytes as upper-case hexadecimal pairs separated by [separator].
 *
 * @param separator text placed between bytes, a single space by default.
 * @return e.g. `"0A FF 10"`, or an empty string for an empty array.
 */
fun ByteArray.toHexString(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }

/** Number of bytes in words, e.g. `"1 byte"` or `"20 bytes"`. */
fun ByteArray.sizeInWords(): String = if (size == 1) "1 byte" else "$size bytes"

/**
 * Renders bytes as printable 7-bit ASCII, replacing anything outside 0x20..0x7E with '.'.
 *
 * This mirrors the right-hand column of a classic hex dump and is always lossless in length:
 * one output character per input byte.
 *
 * @return the printable representation.
 */
fun ByteArray.toPrintableAscii(): String = buildString(size) {
    this@toPrintableAscii.forEach { byte ->
        val value = byte.toInt() and 0xFF
        append(if (value in 0x20..0x7E) value.toChar() else '.')
    }
}

/**
 * Decodes the bytes as UTF-8 only if they form a valid UTF-8 sequence.
 *
 * Android's default decoder silently substitutes U+FFFD for malformed input, which would
 * misrepresent binary data as text. A strict decoder is used instead so the UI can show
 * "not valid UTF-8" rather than a misleading string.
 *
 * @return the decoded string, or `null` when the bytes are not valid UTF-8.
 */
fun ByteArray.toUtf8OrNull(): String? = runCatching {
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        .decode(java.nio.ByteBuffer.wrap(this))
        .toString()
}.getOrNull()

/**
 * Reads a little-endian unsigned 16-bit integer, the byte order used by Bluetooth.
 *
 * @param offset index of the low byte.
 * @return the value in 0..65535.
 */
fun ByteArray.uint16LE(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)
