package com.example.bleexplorer.data.nordic

import android.content.Context
import android.net.Uri
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.domain.repository.BleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.nordicsemi.android.dfu.DfuProgressListenerAdapter
import no.nordicsemi.android.dfu.DfuServiceController
import no.nordicsemi.android.dfu.DfuServiceInitiator
import no.nordicsemi.android.dfu.DfuServiceListenerHelper
import javax.inject.Inject
import javax.inject.Singleton

/** Progress of a Nordic DFU transfer. */
sealed interface DfuState {
    /** No update running. */
    data object Idle : DfuState

    /**
     * An update is in progress.
     *
     * @property address target device.
     * @property stage human-readable stage (connecting, enabling DFU mode, uploading…).
     * @property percent upload progress 0–100, `null` before upload starts.
     * @property speedKbps current transfer speed in kB/s.
     * @property part current firmware part (SoftDevice/bootloader and application can be two).
     * @property totalParts number of parts.
     */
    data class Running(
        val address: String,
        val stage: String,
        val percent: Int? = null,
        val speedKbps: Float = 0f,
        val part: Int = 1,
        val totalParts: Int = 1,
    ) : DfuState

    /** The firmware was uploaded and the device rebooted into it. */
    data class Completed(val address: String) : DfuState

    /** The user aborted the update. */
    data class Aborted(val address: String) : DfuState

    /** The update failed. */
    data class Failed(val address: String, val message: String) : DfuState
}

/**
 * Real Device Firmware Update for Nordic nRF5 SDK bootloaders using the official
 * `no.nordicsemi.android:dfu` library.
 *
 * Supported: Secure DFU (service 0xFE59, nRF5 SDK 12+) including buttonless entry, and
 * Legacy DFU (nRF5 SDK ≤ 11), with a DFU `.zip` package produced by `nrfutil`.
 *
 * Not supported here: devices running nRF Connect SDK / MCUboot, which update over the SMP
 * (MCUmgr) service instead. Those are detected by [NordicServiceManager] and reported as
 * unsupported rather than attempting an incompatible transfer.
 *
 * Flow: the app's own GATT connection is closed first (the DFU service opens its own
 * connection and may need the device to reboot into the bootloader), then the
 * [DfuService] foreground service performs the transfer and reports progress through
 * [DfuServiceListenerHelper] broadcasts.
 */
@Singleton
class NordicDfuManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: BleRepository,
    private val logger: DiagnosticLogger,
) {
    private val _state = MutableStateFlow<DfuState>(DfuState.Idle)

    /** Current DFU state. */
    val state: StateFlow<DfuState> = _state.asStateFlow()

    private var controller: DfuServiceController? = null

    private val listener = object : DfuProgressListenerAdapter() {
        /** Connecting to the target (or to the bootloader after reboot). */
        override fun onDeviceConnecting(deviceAddress: String) = stage(deviceAddress, "Connecting…")

        /** Initialising the DFU process. */
        override fun onDfuProcessStarting(deviceAddress: String) =
            stage(deviceAddress, "Starting DFU…")

        /** Switching the application into bootloader mode (buttonless DFU). */
        override fun onEnablingDfuMode(deviceAddress: String) =
            stage(deviceAddress, "Enabling DFU mode…")

        /** Upload progress update. */
        override fun onProgressChanged(
            deviceAddress: String,
            percent: Int,
            speed: Float,
            avgSpeed: Float,
            currentPart: Int,
            partsTotal: Int,
        ) {
            _state.value = DfuState.Running(
                deviceAddress,
                "Uploading",
                percent,
                speed,
                currentPart,
                partsTotal
            )
        }

        /** Bootloader is validating the received image. */
        override fun onFirmwareValidating(deviceAddress: String) =
            stage(deviceAddress, "Validating firmware…")

        /** Upload finished and the device rebooted into the new firmware. */
        override fun onDfuCompleted(deviceAddress: String) {
            logger.i(TAG, "DFU completed for $deviceAddress")
            controller = null
            _state.value = DfuState.Completed(deviceAddress)
        }

        /** The user aborted. */
        override fun onDfuAborted(deviceAddress: String) {
            logger.w(TAG, "DFU aborted for $deviceAddress")
            controller = null
            _state.value = DfuState.Aborted(deviceAddress)
        }

        /** The library reported an error. */
        override fun onError(deviceAddress: String, error: Int, errorType: Int, message: String?) {
            logger.e(TAG, "DFU error $error: $message")
            controller = null
            _state.value = DfuState.Failed(deviceAddress, message ?: "DFU error $error")
        }
    }

    init {
        DfuServiceInitiator.createDfuNotificationChannel(context)
        DfuServiceListenerHelper.registerProgressListener(context, listener)
    }

    /**
     * Starts a firmware update.
     *
     * @param address target device MAC address.
     * @param deviceName name shown in the progress notification.
     * @param firmwareZip content URI of a DFU `.zip` package chosen by the user.
     */
    suspend fun start(address: String, deviceName: String?, firmwareZip: Uri) {
        if (_state.value is DfuState.Running) return
        _state.value = DfuState.Running(address, "Closing app connection…")
        // Release our GATT connection; two simultaneous connections would break the bootloader handshake.
        repository.disconnect(address)
        logger.i(TAG, "Starting DFU for $address")
        controller = DfuServiceInitiator(address)
            .setDeviceName(deviceName)
            .setKeepBond(true)
            .setForeground(true)
            .setUnsafeExperimentalButtonlessServiceInSecureDfuEnabled(true)
            .setPacketsReceiptNotificationsEnabled(true)
            .setPrepareDataObjectDelay(300L)
            .setZip(firmwareZip)
            .start(context, DfuService::class.java)
    }

    /** Aborts the running update; the device stays in bootloader mode until updated. */
    fun abort() {
        controller?.abort()
    }

    /** Clears a finished/failed state so the UI returns to idle. */
    fun reset() {
        if (_state.value !is DfuState.Running) _state.value = DfuState.Idle
    }

    /** Publishes a non-upload stage. */
    private fun stage(address: String, text: String) {
        _state.value = DfuState.Running(address, text)
    }

    private companion object {
        const val TAG = "DFU"
    }
}
