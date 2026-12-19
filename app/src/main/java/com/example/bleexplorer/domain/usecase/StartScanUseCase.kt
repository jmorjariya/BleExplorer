package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/**
 * Starts a BLE scan using the user's scan mode and timeout settings.
 *
 * Duplicate starts are harmless: the repository ignores them while a scan is running.
 */
class StartScanUseCase @Inject constructor(
    private val repository: BleRepository,
    private val preferences: DevicePreferences,
) {
    /**
     * Starts scanning for nearby Bluetooth Low Energy devices.
     *
     * Checks Bluetooth availability, location requirements and Android scan throttling
     * before starting; discovered devices are exposed through
     * [BleRepository.discoveredDevices].
     *
     * @return success when a scan is running, otherwise the reason it could not start.
     */
    suspend operator fun invoke(): Result<Unit> {
        val settings = preferences.current()
        val timeout = settings.scanTimeoutSeconds.takeIf { it > 0 }?.let { it * 1_000L }
        return repository.startScan(settings.scanMode, timeout)
    }
}
