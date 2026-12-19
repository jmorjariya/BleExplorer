package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.domain.repository.BleRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Encodes user input and writes it to a characteristic. */
class WriteCharacteristicUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Validates and writes [input] to [ref].
     *
     * Order of checks: input encoding (e.g. invalid HEX) → size limit for [writeType] at the
     * current MTU → the write itself. Data is never truncated.
     *
     * @param address device MAC address.
     * @param ref target characteristic.
     * @param input text typed by the user.
     * @param format how to interpret [input].
     * @param writeType with or without response.
     * @return the bytes written on success, or the validation/GATT failure.
     */
    suspend operator fun invoke(
        address: String,
        ref: CharacteristicRef,
        input: String,
        format: DataFormat,
        writeType: WriteType,
    ): Result<ByteArray> {
        val bytes = PayloadCodec.encode(input, format).getOrElse { return Result.failure(it) }
        val mtu = repository.connection(address).first().mtu
        PayloadLimits.validate(bytes.size, mtu, writeType).getOrElse { return Result.failure(it) }
        return repository.writeCharacteristic(address, ref, bytes, writeType).map { bytes }
    }
}
