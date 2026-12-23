package com.example.bleexplorer.data.nordic

import com.example.bleexplorer.core.constants.GattUuidNames
import java.util.UUID

/**
 * Resolves UUIDs to readable names by combining the SIG registry with vendor registries.
 *
 * New vendor modules can contribute names by adding their maps here, which keeps the UI
 * free of protocol knowledge.
 */
object UuidNameResolver {
    private val services = GattUuidNames.services + NordicUuidRegistry.serviceNames
    private val characteristics =
        GattUuidNames.characteristics + NordicUuidRegistry.characteristicNames

    /**
     * Returns the name of a service.
     *
     * @param uuid service UUID.
     * @return the known name, or `null` for unknown/custom services.
     */
    fun serviceName(uuid: UUID): String? = services[uuid]

    /**
     * Returns the name of a characteristic.
     *
     * @param uuid characteristic UUID.
     * @return the known name, or `null`.
     */
    fun characteristicName(uuid: UUID): String? = characteristics[uuid]

    /**
     * Returns the name of a descriptor.
     *
     * @param uuid descriptor UUID.
     * @return the known name, or `null`.
     */
    fun descriptorName(uuid: UUID): String? = GattUuidNames.descriptors[uuid]

    /**
     * Returns the company name for a manufacturer-data company identifier.
     *
     * @param companyId Bluetooth SIG company identifier.
     * @return the company name, or `null` when not in the curated list.
     */
    fun companyName(companyId: Int): String? = GattUuidNames.companies[companyId]
}
