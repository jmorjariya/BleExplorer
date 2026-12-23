package com.example.bleexplorer.data.repository

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.bluetooth.BluetoothStateMonitor
import com.example.bleexplorer.core.common.ApplicationScope
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DefaultDispatcher
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.TimeProvider
import com.example.bleexplorer.data.bluetooth.BleAdvertisementParser
import com.example.bleexplorer.data.bluetooth.BleConnectionManager
import com.example.bleexplorer.data.bluetooth.BleScanner
import com.example.bleexplorer.data.bluetooth.ConnectOptions
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BleScanResult
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.domain.repository.ScanStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default [BleRepository].
 *
 * Scanning is implemented here (the connection work is delegated to [BleConnectionManager]):
 * - Advertisements are merged per address, so duplicates update one entry and count hits.
 * - The published list is refreshed at most every [PUBLISH_INTERVAL_MS], decoupling UI
 *   recomposition from the advertisement rate (which can exceed hundreds per second).
 * - Android silently ignores more than 5 scan starts per 30 s; starts are tracked and
 *   refused early with a clear message instead.
 * - A second `startScan` while scanning is a no-op, preventing duplicate scans.
 * - Scanning stops when the whole app goes to the background (it is registered as a
 *   process-lifecycle observer), but *not* on configuration changes.
 */
@Singleton
class BleRepositoryImpl @Inject constructor(
    private val scanner: BleScanner,
    private val connectionManager: BleConnectionManager,
    private val stateMonitor: BluetoothStateMonitor,
    private val parser: BleAdvertisementParser,
    private val timeProvider: TimeProvider,
    private val logger: DiagnosticLogger,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : BleRepository, DefaultLifecycleObserver {

    override val bluetoothAvailability: StateFlow<BluetoothAvailability> = stateMonitor.availability
    override val locationServicesRequired: Boolean get() = stateMonitor.locationServicesRequired

    private val _scanStatus = MutableStateFlow(ScanStatus())
    override val scanStatus: StateFlow<ScanStatus> = _scanStatus.asStateFlow()

    private val _devices = MutableStateFlow<List<BleDevice>>(emptyList())
    override val discoveredDevices: StateFlow<List<BleDevice>> = _devices.asStateFlow()

    override val connections: StateFlow<Map<String, DeviceConnection>> =
        connectionManager.connections

    private val lock = Any()
    private val deviceMap = LinkedHashMap<String, BleDevice>()
    private var dirty = false
    private var scanJob: Job? = null
    private val scanStarts = ArrayDeque<Long>()

    init {
        // Keep bond state of listed devices current.
        scope.launch {
            stateMonitor.bondEvents.collect { (address, bond) ->
                synchronized(lock) {
                    deviceMap[address]?.let {
                        deviceMap[address] = it.copy(bondState = bond); dirty = true
                    }
                }
                publish(force = true)
            }
        }
        // Stop scanning automatically if Bluetooth is switched off.
        scope.launch {
            stateMonitor.availability.collect { if (it != BluetoothAvailability.ON) stopScan() }
        }
    }

    /** Checks preconditions and throttling, then launches the scan collector. */
    override fun startScan(mode: ScanMode, timeoutMillis: Long?): Result<Unit> =
        synchronized(lock) {
            if (scanJob?.isActive == true) return Result.success(Unit)
            when (stateMonitor.availability.value) {
                BluetoothAvailability.UNAVAILABLE -> return fail(BleException.BluetoothUnavailable())
                BluetoothAvailability.ON -> Unit
                else -> return fail(BleException.BluetoothDisabled())
            }
            if (!stateMonitor.isLocationEnabled()) return fail(BleException.LocationServicesDisabled())
            val now = timeProvider.nowMillis()
            while (scanStarts.isNotEmpty() && now - scanStarts.first() >= BleConstants.SCAN_THROTTLE_WINDOW_MS) scanStarts.removeFirst()
            if (scanStarts.size >= BleConstants.MAX_SCAN_STARTS_PER_WINDOW) {
                val wait =
                    (BleConstants.SCAN_THROTTLE_WINDOW_MS - (now - scanStarts.first())) / 1000 + 1
                return fail(BleException.ScanThrottled(wait))
            }
            scanStarts.addLast(now)
            _scanStatus.value =
                ScanStatus(isScanning = true, startedAtMillis = now, timeoutMillis = timeoutMillis)
            scanJob = scope.launch(defaultDispatcher) { runScan(mode, timeoutMillis) }
            Result.success(Unit)
        }

    /** Cancels the scan collector, which stops the platform scan. */
    override fun stopScan() {
        val job = synchronized(lock) { scanJob.also { scanJob = null } }
        if (job?.isActive == true) {
            job.cancel()
            _scanStatus.update { it.copy(isScanning = false) }
        }
    }

    /** Clears the device list (and the pending, unpublished copy). */
    override fun clearScanResults() {
        synchronized(lock) { deviceMap.clear(); dirty = false }
        _devices.value = emptyList()
    }

    /**
     * Collects the scanner flow until timeout, cancellation or failure, publishing merged
     * results periodically and pruning devices that went silent.
     */
    private suspend fun runScan(mode: ScanMode, timeoutMillis: Long?) {
        val publisher = scope.launch(defaultDispatcher) {
            while (isActive) {
                delay(PUBLISH_INTERVAL_MS)
                pruneStale()
                publish(force = false)
            }
        }
        try {
            val completed = if (timeoutMillis != null) {
                withTimeoutOrNull(timeoutMillis) { scanner.scan(mode).collect(::merge) } != null
            } else {
                scanner.scan(mode).collect(::merge); true
            }
            _scanStatus.update { it.copy(isScanning = false, stoppedByTimeout = !completed) }
            if (!completed) logger.i(TAG, "Scan stopped after timeout")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            logger.e(TAG, "Scan error", error)
            _scanStatus.update { it.copy(isScanning = false, errorMessage = error.message) }
        } finally {
            publisher.cancel()
            publish(force = true)
            synchronized(lock) { if (scanJob?.isActive != true) scanJob = null }
        }
    }

    /**
     * Merges one advertisement into the device map. Existing entries keep their first-seen
     * time and known name (scan responses do not always repeat the name).
     */
    internal fun merge(result: BleScanResult) {
        val advertisement = parser.parse(result.scanRecord)
        synchronized(lock) {
            val existing = deviceMap[result.address]
            deviceMap[result.address] = existing?.copy(
                name = advertisement.localName ?: existing.name,
                rssi = result.rssi,
                advertisement = advertisement,
                isConnectable = result.isConnectable,
                lastSeenMillis = result.timestampMillis,
                advertisementCount = existing.advertisementCount + 1,
                bondState = result.bondState,
            ) ?: BleDevice(
                address = result.address,
                name = advertisement.localName,
                rssi = result.rssi,
                advertisement = advertisement,
                isConnectable = result.isConnectable,
                firstSeenMillis = result.timestampMillis,
                lastSeenMillis = result.timestampMillis,
                bondState = result.bondState,
            )
            dirty = true
        }
    }

    /** Drops devices not heard from recently, except those with an active connection. */
    private fun pruneStale() {
        val cutoff = timeProvider.nowMillis() - BleConstants.DEVICE_STALE_AFTER_MS
        val connected = connections.value.filterValues { !it.state.isIdle }.keys
        synchronized(lock) {
            if (deviceMap.values.removeIf { it.lastSeenMillis < cutoff && it.address !in connected }) dirty =
                true
        }
    }

    /**
     * Publishes the device map to [discoveredDevices] if it changed.
     *
     * @param force publish even if nothing is marked dirty.
     */
    internal fun publish(force: Boolean) {
        val snapshot = synchronized(lock) {
            if (!dirty && !force) return
            dirty = false
            deviceMap.values.toList()
        }
        _devices.value = snapshot
    }

    /** Delegates to the state monitor; always `true` on Android 12+. */
    override fun isLocationEnabled(): Boolean = stateMonitor.isLocationEnabled()

    /** Maps the shared connection map to one device, de-duplicating identical states. */
    override fun connection(address: String): Flow<DeviceConnection> =
        connections.map { it[address] ?: DeviceConnection(address) }.distinctUntilChanged()

    /** Returns the latest unpublished snapshot so details are current even between publishes. */
    override fun device(address: String): BleDevice? = synchronized(lock) { deviceMap[address] }

    /** Refuses immediately when Bluetooth is off; otherwise hands over to the connection manager. */
    override fun connect(address: String, options: ConnectOptions): Result<Unit> {
        if (stateMonitor.availability.value != BluetoothAvailability.ON) return Result.failure(
            BleException.BluetoothDisabled()
        )
        connectionManager.connect(address, options)
        return Result.success(Unit)
    }

    /** Disconnects through the connection manager. */
    override suspend fun disconnect(address: String): Result<Unit> =
        runBle { connectionManager.disconnect(address) }

    /** Disconnects every device. */
    override fun disconnectAll() = connectionManager.disconnectAll()

    /** Re-runs discovery through the GATT queue. */
    override suspend fun discoverServices(address: String): Result<List<BleService>> =
        runBle { connectionManager.discoverServices(address) }

    /** Reads through the GATT queue. */
    override suspend fun readCharacteristic(
        address: String,
        ref: CharacteristicRef
    ): Result<ByteArray> =
        runBle { connectionManager.read(address, ref) }

    /** Writes through the GATT queue; the client validates size and never truncates. */
    override suspend fun writeCharacteristic(
        address: String,
        ref: CharacteristicRef,
        data: ByteArray,
        writeType: WriteType,
    ): Result<Unit> = runBle { connectionManager.write(address, ref, data, writeType) }

    /** Reads a descriptor through the GATT queue. */
    override suspend fun readDescriptor(
        address: String,
        ref: CharacteristicRef,
        descriptorUuid: UUID
    ): Result<ByteArray> =
        runBle { connectionManager.readDescriptor(address, ref, descriptorUuid) }

    /** Writes the CCCD; success means the remote device acknowledged it. */
    override suspend fun setNotificationMode(
        address: String,
        ref: CharacteristicRef,
        mode: NotificationMode
    ): Result<Unit> =
        runBle { connectionManager.setNotificationMode(address, ref, mode) }

    /** Hot flow of notifications/indications for the device. */
    override fun notifications(address: String): Flow<CharacteristicValue> =
        connectionManager.notifications(address)

    /** Reads link RSSI through the GATT queue. */
    override suspend fun readRssi(address: String): Result<Int> =
        runBle { connectionManager.readRssi(address) }

    /** Starts or stops periodic RSSI reads (stopped automatically on disconnection). */
    override fun setRssiPolling(address: String, intervalMillis: Long?) {
        if (intervalMillis == null) connectionManager.stopRssiPolling(address) else connectionManager.startRssiPolling(
            address,
            intervalMillis
        )
    }

    /** Reports whether periodic RSSI reads are active. */
    override fun isRssiPolling(address: String): Boolean = connectionManager.isRssiPolling(address)

    /** Negotiates the MTU through the GATT queue. */
    override suspend fun requestMtu(address: String, mtu: Int): Result<Int> =
        runBle { connectionManager.requestMtu(address, mtu) }

    /** Requests a connection priority preset. */
    override suspend fun requestConnectionPriority(
        address: String,
        priority: ConnectionPriority
    ): Result<Unit> =
        runBle { connectionManager.requestConnectionPriority(address, priority) }

    /** Starts Android's own pairing UI; fails if Android refuses the request. */
    override fun createBond(address: String): Result<Unit> =
        if (connectionManager.createBond(address)) Result.success(Unit) else Result.failure(
            BleException.OperationRejected("Pairing")
        )

    /** Process went to the background: stop scanning to save battery. */
    override fun onStop(owner: LifecycleOwner) {
        stopScan()
    }

    /** Records a precondition failure in the scan status and returns it. */
    private fun fail(error: BleException): Result<Unit> {
        logger.w(TAG, error.message ?: "Scan refused")
        _scanStatus.update { it.copy(isScanning = false, errorMessage = error.message) }
        return Result.failure(error)
    }

    /**
     * Runs a BLE call, converting exceptions to [Result] while letting coroutine
     * cancellation propagate.
     */
    private suspend fun <T> runBle(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        logger.e(TAG, "Operation failed", error)
        Result.failure(error)
    }

    private companion object {
        const val TAG = "Repository"
        const val PUBLISH_INTERVAL_MS = 250L
    }
}
