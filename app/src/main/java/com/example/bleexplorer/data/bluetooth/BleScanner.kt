package com.example.bleexplorer.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.example.bleexplorer.core.bluetooth.AndroidBluetoothStateMonitor
import com.example.bleexplorer.core.bluetooth.BluetoothStateMonitor
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.permissions.BlePermissions
import com.example.bleexplorer.core.utils.TimeProvider
import com.example.bleexplorer.data.model.BleScanResult
import com.example.bleexplorer.data.model.BondState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Trade-off between discovery latency and battery use (`ScanSettings.SCAN_MODE_*`). */
enum class ScanMode(val label: String) {
    LOW_POWER("Low power"),
    BALANCED("Balanced"),
    LOW_LATENCY("Low latency"),
}

/**
 * Low-level BLE scanner abstraction.
 *
 * The scan runs exactly as long as the returned flow is collected, which makes it impossible
 * to "forget" a running scan: cancelling the collecting coroutine (timeout, user stop,
 * ViewModel cleared) always calls `stopScan`.
 */
interface BleScanner {
    /**
     * Starts a scan and emits every advertisement received, including duplicates.
     *
     * @param mode scan duty cycle.
     * @return a cold flow; it fails with a [BleException] if scanning cannot start or the
     *   platform reports a scan failure.
     */
    fun scan(mode: ScanMode): Flow<BleScanResult>
}

/**
 * [BleScanner] implemented with `BluetoothLeScanner`.
 *
 * No hardware `ScanFilter`s are used: filtering is applied in software so filters can be
 * changed instantly without restarting the scan (and hitting Android's 5-starts-per-30s
 * throttle). The trade-off is that Android may pause unfiltered scans while the screen is
 * off, which is acceptable because this app only scans in the foreground.
 */
@Singleton
class AndroidBleScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val stateMonitor: BluetoothStateMonitor,
    private val timeProvider: TimeProvider,
    private val logger: DiagnosticLogger,
) : BleScanner {

    /**
     * Verifies preconditions, registers a [ScanCallback] and bridges it into a flow.
     *
     * Preconditions checked in order: adapter present, adapter on, permission granted,
     * location services on (Android ≤ 11 only).
     */
    @SuppressLint("MissingPermission")
    override fun scan(mode: ScanMode): Flow<BleScanResult> = callbackFlow {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw BleException.BluetoothUnavailable()
        if (!adapter.isEnabled) throw BleException.BluetoothDisabled()
        if (!BlePermissions.canScan(context)) throw BleException.PermissionDenied(BlePermissions.scanPermission())
        if (!stateMonitor.isLocationEnabled()) throw BleException.LocationServicesDisabled()
        val scanner = adapter.bluetoothLeScanner ?: throw BleException.BluetoothDisabled()
        val canReadBond = BlePermissions.canConnect(context)

        val callback = object : ScanCallback() {
            /** Forwards each advertisement; called on the main thread by the stack. */
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(result.toModel(canReadBond))
            }

            /** Forwards batched results (only used if a report delay is configured). */
            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { trySend(it.toModel(canReadBond)) }
            }

            /** Terminates the flow with a typed error so the UI can explain the failure. */
            override fun onScanFailed(errorCode: Int) {
                logger.e(TAG, "Scan failed: ${BleException.describeScanError(errorCode)}")
                close(BleException.ScanFailed(errorCode))
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(mode.toAndroid())
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            // Also report BLE 5 extended advertisements when the controller supports them.
            .setLegacy(!adapter.isLeExtendedAdvertisingSupported)
            .setReportDelay(0)
            .build()

        logger.i(TAG, "Starting scan (${mode.label})")
        scanner.startScan(null, settings, callback)

        awaitClose {
            // stopScan throws if Bluetooth was switched off meanwhile; that is harmless.
            runCatching { scanner.stopScan(callback) }
            logger.i(TAG, "Scan stopped")
        }
    }

    /** Converts a platform [ScanResult] into the pure-Kotlin [BleScanResult]. */
    @SuppressLint("MissingPermission")
    private fun ScanResult.toModel(canReadBond: Boolean): BleScanResult = BleScanResult(
        address = device.address,
        rssi = rssi,
        scanRecord = scanRecord?.bytes ?: ByteArray(0),
        isConnectable = isConnectable,
        timestampMillis = timeProvider.nowMillis(),
        bondState = if (canReadBond) AndroidBluetoothStateMonitor.mapBondState(device.bondState) else BondState.NONE,
    )

    /** Maps [ScanMode] to the `ScanSettings` constant. */
    private fun ScanMode.toAndroid(): Int = when (this) {
        ScanMode.LOW_POWER -> ScanSettings.SCAN_MODE_LOW_POWER
        ScanMode.BALANCED -> ScanSettings.SCAN_MODE_BALANCED
        ScanMode.LOW_LATENCY -> ScanSettings.SCAN_MODE_LOW_LATENCY
    }

    private companion object {
        const val TAG = "Scanner"
    }
}
