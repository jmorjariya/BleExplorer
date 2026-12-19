package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Negotiates the ATT MTU. */
class RequestMtuUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Requests [mtu] on [address]. The peer may agree to a smaller value.
     *
     * @param address device MAC address.
     * @param mtu desired MTU, 23–517.
     * @return the negotiated MTU or the failure.
     */
    suspend operator fun invoke(address: String, mtu: Int): Result<Int> {
        if (mtu !in PayloadLimits.DEFAULT_MTU..PayloadLimits.MAX_MTU) {
            return Result.failure(BleException.InvalidPayload("MTU must be between ${PayloadLimits.DEFAULT_MTU} and ${PayloadLimits.MAX_MTU}"))
        }
        return repository.requestMtu(address, mtu)
    }
}
