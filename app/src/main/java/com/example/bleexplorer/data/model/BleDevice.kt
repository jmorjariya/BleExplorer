package com.example.bleexplorer.data.model

import java.util.UUID

/** Coarse device category inferred only from advertisement content. */
enum class AdvertisedDeviceType(val label: String) {
    UNKNOWN("BLE device"),
    IBEACON("iBeacon"),
    EDDYSTONE("Eddystone beacon"),
    NORDIC_UART("Nordic UART device"),
    NORDIC_DFU("Nordic DFU target"),
    NORDIC("Nordic nRF device"),
    HEART_RATE("Heart rate sensor"),
    BATTERY("Battery device"),
    APPLE("Apple device"),
    MICROSOFT("Microsoft device"),
    GOOGLE_FAST_PAIR("Google Fast Pair device"),
}

/**
 * Parsed contents of one advertising packet (plus scan response, as merged by Android).
 *
 * @property flags AD type 0x01, or `null` when absent.
 * @property localName complete or shortened local name.
 * @property serviceUuids advertised 16/32/128-bit service UUIDs, expanded to 128-bit.
 * @property serviceData service data keyed by service UUID.
 * @property manufacturerData manufacturer data keyed by Bluetooth SIG company identifier.
 * @property txPowerLevel advertised TX power in dBm.
 * @property appearance GAP appearance value.
 * @property deviceType best-effort category derived from the fields above.
 * @property nordicEvidence why the device is considered Nordic-based, or `null` when there is
 *   no advertisement evidence. The device name is intentionally never used as evidence.
 */
class BleAdvertisement(
    val flags: Int? = null,
    val localName: String? = null,
    val serviceUuids: List<UUID> = emptyList(),
    val serviceData: Map<UUID, ByteArray> = emptyMap(),
    val manufacturerData: Map<Int, ByteArray> = emptyMap(),
    val txPowerLevel: Int? = null,
    val appearance: Int? = null,
    val deviceType: AdvertisedDeviceType = AdvertisedDeviceType.UNKNOWN,
    val nordicEvidence: String? = null,
) {
    /** `true` when advertisement content (not the name) identifies a Nordic device or service. */
    val isNordic: Boolean get() = nordicEvidence != null

    /** Content-based equality; `ByteArray` map values are compared by content. */
    override fun equals(other: Any?): Boolean = other is BleAdvertisement &&
            flags == other.flags && localName == other.localName && serviceUuids == other.serviceUuids &&
            txPowerLevel == other.txPowerLevel && appearance == other.appearance &&
            deviceType == other.deviceType && nordicEvidence == other.nordicEvidence &&
            serviceData.contentEquals(other.serviceData) && manufacturerData.contentEquals(other.manufacturerData)

    /** Hash consistent with [equals]; byte payloads are excluded for speed. */
    override fun hashCode(): Int =
        listOf(flags, localName, serviceUuids, txPowerLevel, appearance, deviceType).hashCode()

    /** Compares two maps of byte arrays by content. */
    private fun <K> Map<K, ByteArray>.contentEquals(other: Map<K, ByteArray>): Boolean =
        size == other.size && all { (k, v) -> other[k]?.contentEquals(v) == true }
}

/**
 * A raw advertisement as delivered by the platform scanner, before aggregation.
 *
 * Keeping the raw `scanRecord` bytes lets [com.example.bleexplorer.data.bluetooth.BleAdvertisementParser]
 * do all parsing in pure Kotlin, which is unit-testable without Android.
 */
class BleScanResult(
    val address: String,
    val rssi: Int,
    val scanRecord: ByteArray,
    val isConnectable: Boolean,
    val timestampMillis: Long,
    val bondState: BondState = BondState.NONE,
)

/**
 * A device discovered by scanning, aggregated over all of its advertisements.
 *
 * @property address MAC address (may be a resolvable private address that changes over time).
 * @property name local name from the advertisement, or `null`.
 * @property rssi RSSI of the most recent advertisement in dBm.
 * @property advertisement most recent parsed advertisement.
 * @property isConnectable whether the last advertisement was connectable.
 * @property firstSeenMillis when the device was first seen in this scan session.
 * @property lastSeenMillis when the most recent advertisement arrived.
 * @property advertisementCount number of advertisements received (duplicates included).
 * @property bondState pairing state known to Android.
 */
data class BleDevice(
    val address: String,
    val name: String?,
    val rssi: Int,
    val advertisement: BleAdvertisement,
    val isConnectable: Boolean,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long,
    val advertisementCount: Int = 1,
    val bondState: BondState = BondState.NONE,
) {
    /** Name to display, with a placeholder for devices that do not advertise one. */
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: UNKNOWN_NAME

    /** `true` when the device did not advertise a local name. */
    val isUnnamed: Boolean get() = name.isNullOrBlank()

    companion object {
        const val UNKNOWN_NAME = "Unknown device"
    }
}
