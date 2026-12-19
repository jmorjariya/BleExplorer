package com.example.bleexplorer.domain.usecase

import com.example.bleexplorer.domain.repository.BleRepository
import javax.inject.Inject

/** Stops the running BLE scan. */
class StopScanUseCase @Inject constructor(private val repository: BleRepository) {
    /** Stops scanning; does nothing when no scan is running. */
    operator fun invoke() = repository.stopScan()
}
