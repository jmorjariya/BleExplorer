package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Disconnects from a device and releases its GATT resources. */
class DisconnectDeviceUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Disconnects from [address], cancelling any pending connect or auto-reconnect.
     *
     * @param address device MAC address.
     * @return success, or the error raised while disconnecting.
     */
    suspend operator fun invoke(address: String): Result<Unit> = repository.disconnect(address)
}
