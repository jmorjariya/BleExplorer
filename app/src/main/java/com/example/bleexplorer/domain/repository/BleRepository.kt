package com.example.bleexplorer.domain.repository

import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.data.bluetooth.ConnectOptions
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.WriteType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Scan lifecycle as seen by the UI.
 *
 * @property isScanning `true` while a scan is running.
 * @property startedAtMillis when the current scan started.
 * @property timeoutMillis automatic stop after this long, `null` for no timeout.
 * @property errorMessage reason the last scan failed, if it did.
 * @property stoppedByTimeout `true` when the last scan ended because of its timeout.
 */
data class ScanStatus(
    val isScanning: Boolean = false,
    val startedAtMillis: Long? = null,
    val timeoutMillis: Long? = null,
    val errorMessage: String? = null,
    val stoppedByTimeout: Boolean = false,
)

/**
 * Single entry point the domain and presentation layers use for Bluetooth LE.
 *
 * Suspending operations return [Result] and never throw for BLE failures, so callers can
 * show errors without try/catch. Observable state is exposed as [StateFlow] for the UI.
 */
interface BleRepository {
    /** Local adapter power state. */
    val bluetoothAvailability: StateFlow<BluetoothAvailability>

    /** Current scan status. */
    val scanStatus: StateFlow<ScanStatus>

    /** Devices discovered so far, unsorted and unfiltered. */
    val discoveredDevices: StateFlow<List<BleDevice>>

    /** Connection state of every device the app connected to. */
    val connections: StateFlow<Map<String, DeviceConnection>>

    /** `true` on Android versions that require location services for scanning. */
    val locationServicesRequired: Boolean

    /**
     * Checks whether location services are on (always `true` when not required).
     *
     * @return location services state.
     */
    fun isLocationEnabled(): Boolean

    /**
     * Starts scanning unless a scan is already running.
     *
     * @param mode scan duty cycle.
     * @param timeoutMillis automatic stop after this long, `null` to scan until stopped.
     * @return success if the scan is running (newly started or already active), otherwise
     *   the precondition that failed.
     */
    fun startScan(mode: ScanMode, timeoutMillis: Long?): Result<Unit>

    /** Stops the current scan, if any. */
    fun stopScan()

    /** Removes all discovered devices from the list. */
    fun clearScanResults()

    /**
     * Observes one device's connection state.
     *
     * @param address device MAC address.
     * @return a flow that emits a default DISCONNECTED state for unknown devices.
     */
    fun connection(address: String): Flow<DeviceConnection>

    /**
     * Looks up a discovered device.
     *
     * @param address device MAC address.
     * @return the device or `null` if it has not been seen in a scan.
     */
    fun device(address: String): BleDevice?

    /**
     * Starts connecting; progress is reported through [connection].
     *
     * @return success if an attempt started or one was already in progress.
     */
    fun connect(address: String, options: ConnectOptions): Result<Unit>

    /** Disconnects and releases the device's GATT resources. */
    suspend fun disconnect(address: String): Result<Unit>

    /** Disconnects every device (used when the app is finishing). */
    fun disconnectAll()

    /** Re-runs service discovery. */
    suspend fun discoverServices(address: String): Result<List<BleService>>

    /** Reads a characteristic. */
    suspend fun readCharacteristic(address: String, ref: CharacteristicRef): Result<ByteArray>

    /** Writes a characteristic without truncating. */
    suspend fun writeCharacteristic(
        address: String,
        ref: CharacteristicRef,
        data: ByteArray,
        writeType: WriteType
    ): Result<Unit>

    /** Reads a descriptor. */
    suspend fun readDescriptor(
        address: String,
        ref: CharacteristicRef,
        descriptorUuid: UUID
    ): Result<ByteArray>

    /** Configures notifications/indications through the CCCD. */
    suspend fun setNotificationMode(
        address: String,
        ref: CharacteristicRef,
        mode: NotificationMode
    ): Result<Unit>

    /** Incoming notification/indication values for a device. */
    fun notifications(address: String): Flow<CharacteristicValue>

    /** Reads the link RSSI. */
    suspend fun readRssi(address: String): Result<Int>

    /**
     * Enables or disables periodic RSSI reads.
     *
     * @param intervalMillis polling interval, or `null` to stop.
     */
    fun setRssiPolling(address: String, intervalMillis: Long?)

    /** `true` while periodic RSSI reads are running for [address]. */
    fun isRssiPolling(address: String): Boolean

    /** Negotiates the ATT MTU and returns the agreed value. */
    suspend fun requestMtu(address: String, mtu: Int): Result<Int>

    /** Requests a connection priority. */
    suspend fun requestConnectionPriority(
        address: String,
        priority: ConnectionPriority
    ): Result<Unit>

    /** Starts the Android pairing flow. */
    fun createBond(address: String): Result<Unit>
}
