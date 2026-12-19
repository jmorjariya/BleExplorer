package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.bluetooth.ConnectOptions
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Connects to a device using the user's connection settings. */
class ConnectDeviceUseCase @Inject constructor(
    private val repository: BleRepository,
    private val preferences: DevicePreferences,
) {
    /**
     * Starts a connection to [address]. Scanning is stopped first because many Android
     * controllers connect slower and less reliably while scanning at a high duty cycle.
     *
     * @param address device MAC address.
     * @return success if an attempt started (or one is already running).
     */
    suspend operator fun invoke(address: String): Result<Unit> {
        val settings = preferences.current()
        repository.stopScan()
        return repository.connect(
            address,
            ConnectOptions(
                timeoutMs = settings.connectionTimeoutSeconds * 1_000L,
                autoReconnect = settings.autoReconnect,
                requestMtu = if (settings.autoRequestMtu) PayloadLimits.MAX_MTU else null,
            ),
        )
    }
}
