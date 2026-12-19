package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Reads the RSSI of a connected device. */
class ReadRssiUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Reads the current RSSI of the link to [address].
     *
     * @param address device MAC address.
     * @return RSSI in dBm or the failure.
     */
    suspend operator fun invoke(address: String): Result<Int> = repository.readRssi(address)
}
