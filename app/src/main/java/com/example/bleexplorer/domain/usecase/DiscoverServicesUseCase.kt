package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Re-runs GATT service discovery on a connected device. */
class DiscoverServicesUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Discovers services on [address].
     *
     * @param address device MAC address.
     * @return the services, or the discovery error.
     */
    suspend operator fun invoke(address: String): Result<List<BleService>> =
        repository.discoverServices(address)
}
