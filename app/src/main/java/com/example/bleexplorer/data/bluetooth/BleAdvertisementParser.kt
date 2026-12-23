package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.extensions.uint16LE
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleAdvertisement
import com.example.bleexplorer.data.nordic.NordicUuidRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses raw advertising data (AD structures) into a [BleAdvertisement].
 *
 * Android's `ScanRecord` already parses some fields, but parsing the raw bytes ourselves:
 * - keeps this logic pure Kotlin and unit-testable on the JVM;
 * - exposes fields `ScanRecord` hides (appearance, 32-bit UUIDs in service data);
 * - tolerates malformed packets, which real-world devices send surprisingly often.
 *
 * Format (Bluetooth Core spec Vol 3, Part C, §11): a sequence of `[length][type][data]`
 * structures where `length` counts the type byte plus data. A zero length terminates the
 * significant part of the packet.
 */
@Singleton
class BleAdvertisementParser @Inject constructor() {

    /**
     * Parses a complete scan record.
     *
     * Malformed structures (length running past the end) stop parsing but keep whatever was
     * decoded before them, so a single bad field never hides the rest of the advertisement.
     *
     * @param record raw bytes from `ScanRecord.getBytes()`.
     * @return the parsed advertisement including device type and Nordic evidence.
     */
    fun parse(record: ByteArray): BleAdvertisement {
        val fields = Fields()
        var index = 0
        while (index < record.size) {
            val length = record[index].toInt() and 0xFF
            if (length == 0) break
            // The structure must fit entirely inside the record; otherwise it is truncated.
            if (index + 1 + length > record.size) break
            val type = record[index + 1].toInt() and 0xFF
            val data = record.copyOfRange(index + 2, index + 1 + length)
            parseStructure(type, data, fields)
            index += length + 1
        }
        return fields.toAdvertisement()
    }

    /**
     * Decodes a single AD structure into [fields].
     *
     * @param type AD type (Bluetooth SIG "Assigned Numbers", Common Data Types).
     * @param data structure payload without length and type bytes.
     * @param fields accumulator updated in place.
     */
    private fun parseStructure(type: Int, data: ByteArray, fields: Fields) {
        when (type) {
            AD_FLAGS -> if (data.isNotEmpty()) fields.flags = data[0].toInt() and 0xFF
            AD_UUID16_INCOMPLETE, AD_UUID16_COMPLETE -> fields.uuids += parseUuids(data, 2)
            AD_UUID32_INCOMPLETE, AD_UUID32_COMPLETE -> fields.uuids += parseUuids(data, 4)
            AD_UUID128_INCOMPLETE, AD_UUID128_COMPLETE -> fields.uuids += parseUuids(data, 16)
            AD_NAME_SHORT -> if (fields.name == null) fields.name = data.decodeToString()
            AD_NAME_COMPLETE -> fields.name = data.decodeToString()
            AD_TX_POWER -> if (data.isNotEmpty()) fields.txPower = data[0].toInt()
            AD_APPEARANCE -> if (data.size >= 2) fields.appearance = data.uint16LE(0)
            AD_SERVICE_DATA_16 -> if (data.size >= 2) {
                fields.serviceData[BleConstants.uuid16(data.uint16LE(0))] =
                    data.copyOfRange(2, data.size)
            }

            AD_SERVICE_DATA_32 -> if (data.size >= 4) {
                fields.serviceData[BleConstants.uuid32(readUInt32LE(data, 0))] =
                    data.copyOfRange(4, data.size)
            }

            AD_SERVICE_DATA_128 -> if (data.size >= 16) {
                fields.serviceData[readUuid128(data, 0)] = data.copyOfRange(16, data.size)
            }

            AD_MANUFACTURER -> if (data.size >= 2) {
                fields.manufacturer[data.uint16LE(0)] = data.copyOfRange(2, data.size)
            }
        }
    }

    /**
     * Reads a list of UUIDs of the given byte [width] (2, 4 or 16), little-endian.
     *
     * Trailing bytes that do not form a whole UUID are ignored.
     */
    private fun parseUuids(data: ByteArray, width: Int): List<UUID> =
        (0 until data.size / width).map { i ->
            val offset = i * width
            when (width) {
                2 -> BleConstants.uuid16(data.uint16LE(offset))
                4 -> BleConstants.uuid32(readUInt32LE(data, offset))
                else -> readUuid128(data, offset)
            }
        }

    /** Reads an unsigned little-endian 32-bit value. */
    private fun readUInt32LE(data: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL

    /**
     * Reads a 128-bit UUID. Over the air it is little-endian, so the bytes are reversed
     * before constructing the big-endian Java [UUID].
     */
    private fun readUuid128(data: ByteArray, offset: Int): UUID {
        val bytes = data.copyOfRange(offset, offset + 16).reversedArray()
        val buffer = ByteBuffer.wrap(bytes)
        return UUID(buffer.long, buffer.long)
    }

    /** Mutable accumulator used while walking AD structures. */
    private class Fields {
        var flags: Int? = null
        var name: String? = null
        val uuids = LinkedHashSet<UUID>()
        val serviceData = LinkedHashMap<UUID, ByteArray>()
        val manufacturer = LinkedHashMap<Int, ByteArray>()
        var txPower: Int? = null
        var appearance: Int? = null

        /** Builds the immutable advertisement and derives type and Nordic evidence. */
        fun toAdvertisement(): BleAdvertisement {
            val uuidList = uuids.toList()
            return BleAdvertisement(
                flags = flags,
                localName = name?.trimEnd('\u0000')?.takeIf { it.isNotBlank() },
                serviceUuids = uuidList,
                serviceData = serviceData,
                manufacturerData = manufacturer,
                txPowerLevel = txPower,
                appearance = appearance,
                deviceType = classify(uuidList, serviceData, manufacturer),
                nordicEvidence = nordicEvidence(uuidList, manufacturer),
            )
        }
    }

    companion object {
        const val AD_FLAGS = 0x01
        const val AD_UUID16_INCOMPLETE = 0x02
        const val AD_UUID16_COMPLETE = 0x03
        const val AD_UUID32_INCOMPLETE = 0x04
        const val AD_UUID32_COMPLETE = 0x05
        const val AD_UUID128_INCOMPLETE = 0x06
        const val AD_UUID128_COMPLETE = 0x07
        const val AD_NAME_SHORT = 0x08
        const val AD_NAME_COMPLETE = 0x09
        const val AD_TX_POWER = 0x0A
        const val AD_SERVICE_DATA_16 = 0x16
        const val AD_APPEARANCE = 0x19
        const val AD_SERVICE_DATA_32 = 0x20
        const val AD_SERVICE_DATA_128 = 0x21
        const val AD_MANUFACTURER = 0xFF

        private const val APPLE_COMPANY_ID = 0x004C
        private const val MICROSOFT_COMPANY_ID = 0x0006
        private val EDDYSTONE_UUID = BleConstants.uuid16(0xFEAA)
        private val FAST_PAIR_UUID = BleConstants.uuid16(0xFE2C)
        private val HEART_RATE_UUID = BleConstants.uuid16(0x180D)
        private val BATTERY_UUID = BleConstants.uuid16(0x180F)

        /**
         * Derives a device category purely from advertisement content.
         *
         * Rules are ordered from most to least specific. The device name is deliberately not
         * consulted because names are user-configurable and unreliable.
         *
         * @return the best matching [AdvertisedDeviceType].
         */
        internal fun classify(
            uuids: List<UUID>,
            serviceData: Map<UUID, ByteArray>,
            manufacturer: Map<Int, ByteArray>,
        ): AdvertisedDeviceType {
            val apple = manufacturer[APPLE_COMPANY_ID]
            return when {
                apple != null && apple.size >= 23 && apple[0] == 0x02.toByte() && apple[1] == 0x15.toByte() ->
                    AdvertisedDeviceType.IBEACON

                EDDYSTONE_UUID in serviceData || EDDYSTONE_UUID in uuids -> AdvertisedDeviceType.EDDYSTONE
                NordicUuidRegistry.NUS_SERVICE in uuids -> AdvertisedDeviceType.NORDIC_UART
                NordicUuidRegistry.SECURE_DFU_SERVICE in uuids || NordicUuidRegistry.LEGACY_DFU_SERVICE in uuids ->
                    AdvertisedDeviceType.NORDIC_DFU

                NordicUuidRegistry.NORDIC_COMPANY_ID in manufacturer ||
                        NordicUuidRegistry.LBS_SERVICE in uuids ||
                        NordicUuidRegistry.THINGY_CONFIGURATION_SERVICE in uuids -> AdvertisedDeviceType.NORDIC

                HEART_RATE_UUID in uuids -> AdvertisedDeviceType.HEART_RATE
                FAST_PAIR_UUID in serviceData || FAST_PAIR_UUID in uuids -> AdvertisedDeviceType.GOOGLE_FAST_PAIR
                apple != null -> AdvertisedDeviceType.APPLE
                MICROSOFT_COMPANY_ID in manufacturer -> AdvertisedDeviceType.MICROSOFT
                BATTERY_UUID in uuids -> AdvertisedDeviceType.BATTERY
                else -> AdvertisedDeviceType.UNKNOWN
            }
        }

        /**
         * Explains why an advertisement indicates a Nordic device, if it does.
         *
         * Accepted evidence: manufacturer data under Nordic's SIG company ID, or an advertised
         * Nordic-defined service UUID. The device name is never used.
         *
         * @return explanation text, or `null` when there is no evidence.
         */
        internal fun nordicEvidence(uuids: List<UUID>, manufacturer: Map<Int, ByteArray>): String? {
            if (NordicUuidRegistry.NORDIC_COMPANY_ID in manufacturer) {
                return "manufacturer data uses Nordic's company ID (0x0059)"
            }
            return uuids.firstNotNullOfOrNull { NordicUuidRegistry.advertisedEvidence[it] }
        }
    }
}
