package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Reads a characteristic value. */
class ReadCharacteristicUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Reads [ref] on [address]. The read is queued behind any in-flight GATT operation.
     *
     * @param address device MAC address.
     * @param ref characteristic to read.
     * @return the bytes read or the failure.
     */
    suspend operator fun invoke(address: String, ref: CharacteristicRef): Result<ByteArray> =
        repository.readCharacteristic(address, ref)
}
