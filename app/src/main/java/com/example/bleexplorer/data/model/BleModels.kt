package com.example.bleexplorer.data.model

import java.time.Instant
import java.util.UUID

/** Pairing state of a remote device, mirroring `BluetoothDevice.BOND_*`. */
enum class BondState(val label: String) {
    NONE("Not bonded"),
    BONDING("Bonding…"),
    BONDED("Bonded"),
}

/** How a characteristic value is written. */
enum class WriteType(val label: String) {
    /** ATT Write Request: the peripheral acknowledges every write. */
    WITH_RESPONSE("Write with response"),

    /** ATT Write Command: no acknowledgement, higher throughput, limited to MTU − 3. */
    WITHOUT_RESPONSE("Write without response"),
}

/** Value written to the Client Characteristic Configuration Descriptor (CCCD). */
enum class NotificationMode {
    DISABLED,
    NOTIFY,
    INDICATE,
}

/** Android connection-interval presets (`BluetoothGatt.CONNECTION_PRIORITY_*`). */
enum class ConnectionPriority(val label: String) {
    BALANCED("Balanced"),
    HIGH("High (low latency)"),
    LOW_POWER("Low power"),
}

/** GATT characteristic property bits (Bluetooth Core spec Vol 3, Part G, 3.3.1.1). */
enum class CharacteristicProperty(val bit: Int, val label: String) {
    BROADCAST(0x01, "Broadcast"),
    READ(0x02, "Read"),
    WRITE_WITHOUT_RESPONSE(0x04, "Write no resp"),
    WRITE(0x08, "Write"),
    NOTIFY(0x10, "Notify"),
    INDICATE(0x20, "Indicate"),
    SIGNED_WRITE(0x40, "Signed write"),
    EXTENDED_PROPERTIES(0x80, "Extended"),
    ;

    companion object {
        /**
         * Decodes the properties bit field reported by Android.
         *
         * @param bits `BluetoothGattCharacteristic.getProperties()`.
         * @return every property whose bit is set.
         */
        fun fromBits(bits: Int): Set<CharacteristicProperty> =
            entries.filterTo(LinkedHashSet()) { bits and it.bit != 0 }
    }
}

/**
 * Stable address of one characteristic on a connected device.
 *
 * UUIDs alone are not unique: a device may expose the same service or characteristic UUID
 * several times (e.g. two Battery services). The Android-assigned instance IDs disambiguate.
 */
data class CharacteristicRef(
    val serviceUuid: UUID,
    val serviceInstanceId: Int,
    val characteristicUuid: UUID,
    val characteristicInstanceId: Int,
)

/** A GATT descriptor belonging to a characteristic. */
data class BleDescriptor(
    val uuid: UUID,
    val characteristic: CharacteristicRef,
)

/**
 * A discovered GATT characteristic with its capabilities.
 *
 * @property ref unique address of the characteristic.
 * @property properties decoded property bits.
 * @property descriptors descriptors attached to the characteristic.
 */
data class BleCharacteristic(
    val ref: CharacteristicRef,
    val properties: Set<CharacteristicProperty>,
    val descriptors: List<BleDescriptor>,
) {
    val uuid: UUID get() = ref.characteristicUuid
    val canRead: Boolean get() = CharacteristicProperty.READ in properties
    val canWrite: Boolean get() = CharacteristicProperty.WRITE in properties
    val canWriteWithoutResponse: Boolean get() = CharacteristicProperty.WRITE_WITHOUT_RESPONSE in properties
    val canNotify: Boolean get() = CharacteristicProperty.NOTIFY in properties
    val canIndicate: Boolean get() = CharacteristicProperty.INDICATE in properties

    /** Write types this characteristic supports, in preference order. */
    val supportedWriteTypes: List<WriteType>
        get() = buildList {
            if (canWrite) add(WriteType.WITH_RESPONSE)
            if (canWriteWithoutResponse) add(WriteType.WITHOUT_RESPONSE)
        }
}

/**
 * A discovered GATT service.
 *
 * @property uuid service UUID.
 * @property instanceId Android instance id disambiguating duplicate UUIDs.
 * @property isPrimary `true` for primary services, `false` for secondary services.
 * @property characteristics characteristics in discovery order.
 * @property includedServiceUuids UUIDs of services included by this one.
 */
data class BleService(
    val uuid: UUID,
    val instanceId: Int,
    val isPrimary: Boolean,
    val characteristics: List<BleCharacteristic>,
    val includedServiceUuids: List<UUID> = emptyList(),
)

/** Where a [CharacteristicValue] came from. */
enum class ValueSource { READ, WRITE, NOTIFICATION, INDICATION }

/**
 * A value received from (or sent to) a characteristic, time-stamped on arrival.
 *
 * `ByteArray` uses identity equality, so equality is overridden to compare content; this
 * keeps `StateFlow` de-duplication meaningful.
 */
class CharacteristicValue(
    val ref: CharacteristicRef,
    val value: ByteArray,
    val timestamp: Instant,
    val source: ValueSource,
) {
    /** Content-based equality over all fields. */
    override fun equals(other: Any?): Boolean = other is CharacteristicValue &&
            ref == other.ref && value.contentEquals(other.value) &&
            timestamp == other.timestamp && source == other.source

    /** Hash consistent with [equals]. */
    override fun hashCode(): Int =
        ((ref.hashCode() * 31 + value.contentHashCode()) * 31 + timestamp.hashCode()) * 31 + source.hashCode()
}
