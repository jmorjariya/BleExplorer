package com.example.bleexplorer.data.nordic

import com.example.bleexplorer.core.constants.BleConstants.uuid16
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.domain.repository.BleRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Nordic-related capabilities found in a device's *discovered* GATT database.
 *
 * Each flag is set only when the exact service (and, where relevant, characteristics) exists;
 * nothing is inferred from the chip family or device name.
 */
data class NordicCapabilities(
    val hasUart: Boolean = false,
    val hasSecureDfu: Boolean = false,
    val hasButtonlessDfu: Boolean = false,
    val hasLegacyDfu: Boolean = false,
    val hasLedButton: Boolean = false,
    val hasThingy: Boolean = false,
    val hasSmp: Boolean = false,
    val hasDeviceInformation: Boolean = false,
) {
    /** `true` when the Nordic DFU library can update this device. */
    val supportsNordicDfu: Boolean get() = hasSecureDfu || hasLegacyDfu

    /** `true` when any Nordic-defined service is present. */
    val any: Boolean get() = hasUart || supportsNordicDfu || hasLedButton || hasThingy || hasSmp
}

/** Values read from the standard Device Information Service (0x180A). */
data class DeviceInformation(
    val entries: List<Pair<String, String>>,
)

/**
 * Entry point for Nordic-specific protocol modules.
 *
 * Detects which Nordic services a connected device exposes and reads the Device
 * Information Service. Feature modules ([NordicUartManager], [NordicDfuManager]) are
 * enabled by the UI only when the matching capability is present.
 */
@Singleton
class NordicServiceManager @Inject constructor(
    private val repository: BleRepository,
) {
    /**
     * Inspects discovered services.
     *
     * @param services the GATT database after discovery.
     * @return the detected capabilities.
     */
    fun capabilities(services: List<BleService>): NordicCapabilities {
        val uuids = services.map { it.uuid }.toSet()
        val secure = services.firstOrNull { it.uuid == NordicUuidRegistry.SECURE_DFU_SERVICE }
        val buttonless = secure?.characteristics?.any {
            it.uuid == NordicUuidRegistry.BUTTONLESS_DFU_WITH_BONDS || it.uuid == NordicUuidRegistry.BUTTONLESS_DFU_WITHOUT_BONDS
        } ?: false
        return NordicCapabilities(
            hasUart = NordicUartManager.findEndpoints(services) != null,
            hasSecureDfu = secure != null,
            hasButtonlessDfu = buttonless,
            hasLegacyDfu = NordicUuidRegistry.LEGACY_DFU_SERVICE in uuids,
            hasLedButton = NordicUuidRegistry.LBS_SERVICE in uuids,
            hasThingy = NordicUuidRegistry.THINGY_CONFIGURATION_SERVICE in uuids,
            hasSmp = NordicUuidRegistry.SMP_SERVICE in uuids,
            hasDeviceInformation = DEVICE_INFORMATION_SERVICE in uuids,
        )
    }

    /**
     * Reads every readable characteristic of the Device Information Service.
     *
     * Characteristics that fail to read are skipped so one restricted field (e.g. a serial
     * number requiring encryption) does not hide the rest.
     *
     * @param address device MAC address.
     * @param services discovered services.
     * @return the readable entries, or `null` when the service is absent.
     */
    suspend fun readDeviceInformation(
        address: String,
        services: List<BleService>
    ): DeviceInformation? {
        val dis = services.firstOrNull { it.uuid == DEVICE_INFORMATION_SERVICE } ?: return null
        val entries = dis.characteristics.filter { it.canRead }.mapNotNull { characteristic ->
            val name = UuidNameResolver.characteristicName(characteristic.uuid)
                ?: characteristic.uuid.toString()
            repository.readCharacteristic(address, characteristic.ref).getOrNull()?.let { bytes ->
                name to formatDisValue(characteristic.uuid, bytes)
            }
        }
        return DeviceInformation(entries)
    }

    /** Formats DIS values: strings as text, binary fields (System ID, PnP ID) as hex. */
    private fun formatDisValue(uuid: UUID, bytes: ByteArray): String =
        if (uuid in BINARY_DIS_FIELDS) {
            bytes.joinToString(" ") { "%02X".format(it) }
        } else {
            bytes.decodeToString().trimEnd('\u0000')
        }

    private companion object {
        val DEVICE_INFORMATION_SERVICE: UUID = uuid16(0x180A)
        val BINARY_DIS_FIELDS = setOf(uuid16(0x2A23), uuid16(0x2A50), uuid16(0x2A2A))
    }
}
