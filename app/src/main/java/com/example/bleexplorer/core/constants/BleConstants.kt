package com.example.bleexplorer.core.constants

import java.util.UUID

/** Protocol constants and default timeouts shared by the BLE layer. */
object BleConstants {
    /** Client Characteristic Configuration Descriptor (0x2902), which controls notify/indicate. */
    val CCCD_UUID: UUID = uuid16(0x2902)

    /** CCCD value that enables notifications (Bluetooth Core spec Vol 3, Part G, 3.3.3.3). */
    val CCCD_ENABLE_NOTIFICATION: ByteArray = byteArrayOf(0x01, 0x00)

    /** CCCD value that enables indications. */
    val CCCD_ENABLE_INDICATION: ByteArray = byteArrayOf(0x02, 0x00)

    /** CCCD value that disables both notifications and indications. */
    val CCCD_DISABLE: ByteArray = byteArrayOf(0x00, 0x00)

    /** Default time allowed for the link to come up before giving up. */
    const val DEFAULT_CONNECTION_TIMEOUT_MS = 15_000L

    /** Default time allowed for one queued GATT procedure. */
    const val DEFAULT_OPERATION_TIMEOUT_MS = 10_000L

    /** Service discovery on large databases can take several seconds over slow intervals. */
    const val SERVICE_DISCOVERY_TIMEOUT_MS = 30_000L

    /** Default automatic scan stop, protecting battery when the user forgets a scan. */
    const val DEFAULT_SCAN_TIMEOUT_MS = 30_000L

    /** Android allows at most this many scan starts per [SCAN_THROTTLE_WINDOW_MS]. */
    const val MAX_SCAN_STARTS_PER_WINDOW = 5

    /** Window for Android's scan-start throttling (Android 7+). */
    const val SCAN_THROTTLE_WINDOW_MS = 30_000L

    /** Devices not heard from for this long are dropped from the list during a scan. */
    const val DEVICE_STALE_AFTER_MS = 60_000L

    private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805F9B34FB"

    /**
     * Expands a 16-bit SIG-assigned UUID to its 128-bit form using the Bluetooth Base UUID.
     *
     * @param short the 16-bit assigned number, e.g. 0x180D.
     * @return the full UUID, e.g. 0000180D-0000-1000-8000-00805F9B34FB.
     */
    fun uuid16(short: Int): UUID = UUID.fromString("%08X$BASE_UUID_SUFFIX".format(short and 0xFFFF))

    /**
     * Expands a 32-bit SIG UUID to 128 bits.
     *
     * @param value the 32-bit value.
     * @return the full UUID.
     */
    fun uuid32(value: Long): UUID =
        UUID.fromString("%08X$BASE_UUID_SUFFIX".format(value and 0xFFFFFFFFL))

    /**
     * Returns the 16-bit short form if [uuid] is based on the Bluetooth Base UUID.
     *
     * @param uuid any UUID.
     * @return the 16-bit value, or `null` for vendor-specific 128-bit UUIDs.
     */
    fun shortForm(uuid: UUID): Int? {
        val text = uuid.toString().uppercase()
        return if (text.endsWith(BASE_UUID_SUFFIX) && text.startsWith("0000")) text.substring(4, 8)
            .toInt(16) else null
    }

    /**
     * Formats a UUID compactly: `0x180D` for SIG UUIDs, full upper-case text otherwise.
     *
     * @param uuid the UUID.
     * @return display text.
     */
    fun format(uuid: UUID): String =
        shortForm(uuid)?.let { "0x%04X".format(it) } ?: uuid.toString().uppercase()

    /**
     * Shortens UUIDs to as few leading groups as it takes to tell them apart. One is usually
     * enough, but some manufacturers only vary the later ones.
     *
     * @param uuids the UUIDs that are shown together.
     * @return display text of each UUID.
     */
    fun abbreviate(uuids: Collection<UUID>): Map<UUID, String> {
        val groups = uuids.associateWith { format(it).split('-') }
        return groups.mapValues { (uuid, own) ->
            val others = (groups - uuid).values
            val needed = (1..own.size).first { count -> others.none { it.take(count) == own.take(count) } }
            own.take(needed).joinToString("-")
        }
    }
}
