package com.example.bleexplorer.presentation.scanner

import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.BleDevice

/** Ends of the RSSI scale in dBm. A range that reaches an end has no limit on that side. */
internal const val WEAKEST_RSSI = -100
internal const val STRONGEST_RSSI = 0

/**
 * User-selected scan result filters. All active criteria must match (logical AND).
 *
 * @property name case-insensitive substring of the advertised name.
 * @property address case-insensitive substring of the MAC address (colons optional).
 * @property serviceUuid substring of an advertised service UUID; matches either the full
 *   UUID text or the short `0x180D` / `180D` form.
 * @property minRssi lowest RSSI to include (dBm).
 * @property maxRssi highest RSSI to include (dBm).
 * @property nordicOnly only devices whose *advertisement* identifies Nordic hardware or
 *   services (never inferred from the name).
 * @property hideUnnamed hide devices without a local name.
 */
data class ScanFilterState(
    val name: String = "",
    val address: String = "",
    val serviceUuid: String = "",
    val minRssi: Int = WEAKEST_RSSI,
    val maxRssi: Int = STRONGEST_RSSI,
    val nordicOnly: Boolean = false,
    val hideUnnamed: Boolean = false,
) {
    /** `true` when any criterion differs from the defaults. */
    val isActive: Boolean get() = this != ScanFilterState()
}

/** Pure filtering and sorting of scan results, kept separate for unit testing. */
object DeviceFilter {

    /**
     * Applies [filter] and optional RSSI sorting.
     *
     * While a scan is running the RSSI of each device changes with every advertisement packet,
     * so sorting by signal would re-order the list continuously (the "shuffle"). To keep the
     * list stable during discovery, signal sorting is applied only when [isScanning] is `false`;
     * during an active scan devices stay in a stable discovery order regardless of [sortBySignal].
     *
     * @param devices unfiltered devices.
     * @param filter active filters.
     * @param sortBySignal strongest first when `true`; otherwise discovery order.
     * @param isScanning whether a scan is currently running.
     * @return the visible devices.
     */
    fun apply(
        devices: List<BleDevice>,
        filter: ScanFilterState,
        sortBySignal: Boolean,
        isScanning: Boolean,
    ): List<BleDevice> {
        val result = devices.filter { matches(it, filter) }
        return if (sortBySignal && !isScanning) {
            result.sortedByDescending { it.rssi }
        } else {
            result.sortedBy { it.firstSeenMillis }
        }
    }

    /**
     * Tests one device against all criteria.
     *
     * @param device the device.
     * @param filter the filters.
     * @return `true` when every active criterion matches.
     */
    fun matches(device: BleDevice, filter: ScanFilterState): Boolean {
        if (filter.name.isNotBlank() && device.name?.contains(
                filter.name.trim(),
                ignoreCase = true
            ) != true
        ) return false
        if (filter.address.isNotBlank()) {
            val needle = filter.address.replace(":", "").trim()
            if (!device.address.replace(":", "").contains(needle, ignoreCase = true)) return false
        }
        if (filter.serviceUuid.isNotBlank() && !matchesService(
                device,
                filter.serviceUuid.trim()
            )
        ) return false
        if (filter.minRssi > WEAKEST_RSSI && device.rssi < filter.minRssi) return false
        if (filter.maxRssi < STRONGEST_RSSI && device.rssi > filter.maxRssi) return false
        if (filter.nordicOnly && !device.advertisement.isNordic) return false
        if (filter.hideUnnamed && device.isUnnamed) return false
        return true
    }

    /** Matches advertised service UUIDs (and service-data UUIDs) against the user's text. */
    private fun matchesService(device: BleDevice, query: String): Boolean {
        val needle = query.removePrefix("0x").removePrefix("0X")
        val uuids = device.advertisement.serviceUuids + device.advertisement.serviceData.keys
        return uuids.any { uuid ->
            uuid.toString().contains(needle, ignoreCase = true) ||
                    BleConstants.format(uuid).contains(needle, ignoreCase = true)
        }
    }
}
