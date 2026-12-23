package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Enables or disables notifications/indications on a characteristic. */
class SubscribeNotificationsUseCase @Inject constructor(private val repository: BleRepository) {
    /**
     * Writes the CCCD of [ref]. Success means the remote device acknowledged the change.
     *
     * @param address device MAC address.
     * @param ref characteristic to (un)subscribe.
     * @param mode NOTIFY, INDICATE or DISABLED.
     * @return success or the failure (e.g. missing CCCD, unsupported property).
     */
    suspend operator fun invoke(
        address: String,
        ref: CharacteristicRef,
        mode: NotificationMode
    ): Result<Unit> =
        repository.setNotificationMode(address, ref, mode)
}
