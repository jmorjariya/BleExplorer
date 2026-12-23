package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.common.ApplicationScope
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.common.GattStatus
import com.example.bleexplorer.core.common.IoDispatcher
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Options for one connection attempt.
 *
 * @property timeoutMs time allowed for the link to come up.
 * @property autoReconnect reconnect automatically after an *unexpected* disconnection.
 * @property maxReconnectAttempts upper bound for automatic reconnect attempts.
 * @property requestMtu MTU to request right after discovery, or `null` to keep the default.
 */
data class ConnectOptions(
    val timeoutMs: Long = BleConstants.DEFAULT_CONNECTION_TIMEOUT_MS,
    val autoReconnect: Boolean = false,
    val maxReconnectAttempts: Int = 5,
    val requestMtu: Int? = null,
)

/**
 * Owns every GATT connection in the app and exposes their state as [StateFlow].
 *
 * Responsibilities:
 * - Exactly one [BleGattClient] per address, reused for the whole process, so the app can
 *   never create several unmanaged `BluetoothGatt` objects for the same device.
 * - A single connection attempt per device at a time; extra `connect` calls are ignored.
 * - Driving the state machine DISCONNECTED → CONNECTING → CONNECTED → DISCOVERING_SERVICES
 *   → READY, with ERROR on timeout/failure and DISCONNECTING on user request.
 * - Distinguishing user-requested from unexpected disconnections and optionally
 *   reconnecting with exponential back-off.
 * - Retrying once on Android's generic GATT_ERROR (133), which is frequently transient.
 * - Throttling high-rate notification values before they reach UI state.
 *
 * Connections live in the application scope, not a ViewModel, so rotating or folding the
 * device never reconnects.
 */
@Singleton
class BleConnectionManager @Inject constructor(
    private val clientFactory: BleGattClientFactory,
    private val logger: DiagnosticLogger,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val clients = ConcurrentHashMap<String, BleGattClient>()
    private val connectJobs = ConcurrentHashMap<String, Job>()
    private val sessionJobs = ConcurrentHashMap<String, List<Job>>()
    private val rssiJobs = ConcurrentHashMap<String, Job>()
    private val options = ConcurrentHashMap<String, ConnectOptions>()
    private val pendingValues =
        ConcurrentHashMap<String, ConcurrentHashMap<CharacteristicRef, CharacteristicValue>>()

    private val _connections = MutableStateFlow<Map<String, DeviceConnection>>(emptyMap())

    /** State of every device the app has tried to connect to, keyed by address. */
    val connections: StateFlow<Map<String, DeviceConnection>> = _connections.asStateFlow()

    /**
     * Starts connecting to [address] unless a connection already exists or is in progress.
     *
     * @param address device MAC address.
     * @param connectOptions timeouts and reconnect behaviour.
     * @return `true` if a new attempt was started, `false` if one was already active.
     */
    fun connect(address: String, connectOptions: ConnectOptions = ConnectOptions()): Boolean {
        synchronized(this) {
            val current = _connections.value[address]?.state ?: BleConnectionState.DISCONNECTED
            if (!current.isIdle || connectJobs[address]?.isActive == true) {
                logger.d(TAG, "Ignoring connect to $address: already $current")
                return false
            }
            options[address] = connectOptions
            updateState(address) {
                DeviceConnection(
                    address = address,
                    state = BleConnectionState.CONNECTING
                )
            }
            connectJobs[address] =
                scope.launch(ioDispatcher) { runConnection(address, attempt = 0) }
            return true
        }
    }

    /**
     * Disconnects from [address], cancelling any connect or reconnect in progress.
     *
     * @param address device MAC address.
     */
    suspend fun disconnect(address: String) {
        options[address]?.let { options[address] = it.copy(autoReconnect = false) }
        connectJobs.remove(address)?.cancel()
        stopRssiPolling(address)
        val client = clients[address]
        if (client == null) {
            updateState(address) {
                it.copy(
                    state = BleConnectionState.DISCONNECTED,
                    reconnectAttempt = 0
                )
            }
            return
        }
        updateState(address) { it.copy(state = BleConnectionState.DISCONNECTING) }
        withContext(ioDispatcher) { client.disconnect() }
        cancelSession(address)
        updateState(address) { disconnectedState(it, errorMessage = null) }
    }

    /** Disconnects every device; used when the user leaves the app for good. */
    fun disconnectAll() {
        clients.keys.forEach { address -> scope.launch(ioDispatcher) { disconnect(address) } }
    }

    /**
     * Re-runs service discovery on a connected device.
     *
     * @param address device MAC address.
     * @return the discovered services.
     */
    suspend fun discoverServices(address: String): List<BleService> {
        val client = readyClient(address, allowConnected = true)
        updateState(address) { it.copy(state = BleConnectionState.DISCOVERING_SERVICES) }
        return try {
            val services = client.discoverServices()
            updateState(address) {
                it.copy(
                    state = BleConnectionState.READY,
                    services = services,
                    subscriptions = emptyMap()
                )
            }
            services
        } catch (error: BleException) {
            updateState(address) {
                it.copy(
                    state = BleConnectionState.READY,
                    errorMessage = error.message
                )
            }
            throw error
        }
    }

    /**
     * Reads a characteristic and records the value.
     *
     * @return the value bytes.
     */
    suspend fun read(address: String, ref: CharacteristicRef): ByteArray {
        val value = readyClient(address).readCharacteristic(ref)
        recordValue(address, CharacteristicValue(ref, value, Instant.now(), ValueSource.READ))
        return value
    }

    /** Writes a characteristic and records what was written. */
    suspend fun write(
        address: String,
        ref: CharacteristicRef,
        data: ByteArray,
        writeType: WriteType
    ) {
        readyClient(address).writeCharacteristic(ref, data, writeType)
        recordValue(address, CharacteristicValue(ref, data, Instant.now(), ValueSource.WRITE))
    }

    /** Reads a descriptor. */
    suspend fun readDescriptor(address: String, ref: CharacteristicRef, uuid: UUID): ByteArray =
        readyClient(address).readDescriptor(ref, uuid)

    /** Writes a descriptor. */
    suspend fun writeDescriptor(
        address: String,
        ref: CharacteristicRef,
        uuid: UUID,
        data: ByteArray
    ) =
        readyClient(address).writeDescriptor(ref, uuid, data)

    /**
     * Changes the CCCD and records the new subscription only after the remote write succeeded.
     */
    suspend fun setNotificationMode(
        address: String,
        ref: CharacteristicRef,
        mode: NotificationMode
    ) {
        readyClient(address).setNotificationMode(ref, mode)
        updateState(address) {
            val subs =
                if (mode == NotificationMode.DISABLED) it.subscriptions - ref else it.subscriptions + (ref to mode)
            it.copy(subscriptions = subs)
        }
    }

    /**
     * Negotiates the MTU and records both the requested and agreed values.
     *
     * @return the agreed MTU.
     */
    suspend fun requestMtu(address: String, mtu: Int): Int {
        val client = readyClient(address)
        updateState(address) { it.copy(requestedMtu = mtu) }
        val agreed = client.requestMtu(mtu)
        updateState(address) { it.copy(mtu = agreed) }
        return agreed
    }

    /** Reads and records the link RSSI. */
    suspend fun readRssi(address: String): Int {
        val rssi = readyClient(address).readRssi()
        updateState(address) { it.copy(rssi = rssi) }
        return rssi
    }

    /** Requests a connection priority and records it when accepted. */
    suspend fun requestConnectionPriority(address: String, priority: ConnectionPriority) {
        readyClient(address).requestConnectionPriority(priority)
        updateState(address) { it.copy(connectionPriority = priority) }
    }

    /**
     * Starts Android pairing for [address]; does not need an active connection.
     *
     * @return `true` if Android accepted the request.
     */
    fun createBond(address: String): Boolean = clientFor(address).createBond()

    /**
     * Polls RSSI every [intervalMs] while the device is READY. Polling stops automatically on
     * disconnection, because the session jobs are cancelled.
     */
    fun startRssiPolling(address: String, intervalMs: Long) {
        stopRssiPolling(address)
        rssiJobs[address] = scope.launch(ioDispatcher) {
            while (isActive && _connections.value[address]?.state == BleConnectionState.READY) {
                runCatching { readRssi(address) }.onFailure { if (it is CancellationException) throw it }
                delay(intervalMs)
            }
        }
    }

    /** Stops RSSI polling for [address]. */
    fun stopRssiPolling(address: String) {
        rssiJobs.remove(address)?.cancel()
    }

    /** `true` while RSSI polling is active for [address]. */
    fun isRssiPolling(address: String): Boolean = rssiJobs[address]?.isActive == true

    /**
     * Notifications for [address]. The flow stays valid across reconnects because the client
     * instance per address is reused.
     */
    fun notifications(address: String): Flow<CharacteristicValue> = clientFor(address).notifications

    /** Current ATT MTU for [address]. */
    fun currentMtu(address: String): Int = _connections.value[address]?.mtu ?: 23

    /**
     * Full connection sequence with GATT_ERROR retry, discovery, optional MTU request and
     * error mapping. Runs in [scope] so it is independent of any screen.
     */
    private suspend fun runConnection(address: String, attempt: Int) {
        val client = clientFor(address)
        val opts = options[address] ?: ConnectOptions()
        try {
            updateState(address) {
                it.copy(
                    state = BleConnectionState.CONNECTING,
                    errorMessage = null,
                    reconnectAttempt = attempt
                )
            }
            connectWithRetry(client, opts.timeoutMs)
            startSession(address, client)
            updateState(address) {
                it.copy(
                    state = BleConnectionState.CONNECTED,
                    mtu = client.mtu.value
                )
            }
            updateState(address) { it.copy(state = BleConnectionState.DISCOVERING_SERVICES) }
            val services = client.discoverServices()
            opts.requestMtu?.let { mtu ->
                runCatching { client.requestMtu(mtu) }
                    .onFailure { logger.w(TAG, "Automatic MTU request failed: ${it.message}") }
            }
            updateState(address) {
                it.copy(
                    state = BleConnectionState.READY,
                    services = services,
                    mtu = client.mtu.value,
                    requestedMtu = opts.requestMtu ?: it.requestedMtu,
                    reconnectAttempt = 0,
                    errorMessage = null,
                )
            }
            logger.i(TAG, "$address ready with ${services.size} services")
        } catch (cancelled: CancellationException) {
            client.close()
            cancelSession(address)
            throw cancelled
        } catch (error: Throwable) {
            logger.e(TAG, "Connection to $address failed", error)
            client.close()
            cancelSession(address)
            updateState(address) {
                disconnectedState(it, error.message ?: "Connection failed").copy(
                    state = BleConnectionState.ERROR
                )
            }
            if (opts.autoReconnect && attempt > 0) scheduleReconnect(address, attempt)
        }
    }

    /** Connects, retrying once after a short pause when Android reports GATT_ERROR (133). */
    private suspend fun connectWithRetry(client: BleGattClient, timeoutMs: Long) {
        try {
            client.connect(timeoutMs)
        } catch (error: BleException.ConnectionFailed) {
            if (error.status != GattStatus.GATT_ERROR) throw error
            logger.w(TAG, "GATT_ERROR on connect, retrying once")
            delay(GATT_ERROR_RETRY_DELAY_MS)
            client.connect(timeoutMs)
        }
    }

    /**
     * Starts per-connection background work: link-loss handling and notification
     * throttling. Cancelled by [cancelSession] whenever the link goes down.
     */
    private fun startSession(address: String, client: BleGattClient) {
        cancelSession(address)
        val buffer = pendingValues.getOrPut(address) { ConcurrentHashMap() }
        buffer.clear()
        val linkJob = scope.launch(ioDispatcher) {
            client.linkEvents.collect { event ->
                if (event is LinkEvent.Disconnected) onLinkLost(address, event)
            }
        }
        val collectJob = scope.launch(ioDispatcher) {
            client.notifications.collect { buffer[it.ref] = it }
        }
        val flushJob = scope.launch(ioDispatcher) {
            while (isActive) {
                delay(VALUE_FLUSH_INTERVAL_MS)
                if (buffer.isNotEmpty()) {
                    val batch = HashMap(buffer)
                    batch.keys.forEach { buffer.remove(it) }
                    updateState(address) { it.copy(latestValues = it.latestValues + batch) }
                }
            }
        }
        sessionJobs[address] = listOf(linkJob, collectJob, flushJob)
    }

    /** Cancels session jobs and RSSI polling for [address]. */
    private fun cancelSession(address: String) {
        sessionJobs.remove(address)?.forEach { it.cancel() }
        stopRssiPolling(address)
    }

    /**
     * Reacts to a link loss reported by the client. User-requested disconnections are handled
     * in [disconnect]; anything else is an unexpected drop that may trigger auto-reconnect.
     */
    private fun onLinkLost(address: String, event: LinkEvent.Disconnected) {
        if (event.requested) return
        val state = _connections.value[address]?.state
        if (state == BleConnectionState.CONNECTING || state == BleConnectionState.DISCONNECTING) return
        val error = BleException.UnexpectedDisconnection(event.status)
        logger.w(TAG, "$address: ${error.message}")
        cancelSession(address)
        updateState(address) {
            disconnectedState(
                it,
                error.message
            ).copy(state = BleConnectionState.ERROR)
        }
        if (options[address]?.autoReconnect == true) scheduleReconnect(address, attempt = 0)
    }

    /**
     * Schedules reconnect attempt `attempt + 1` with exponential back-off (1s, 2s, 4s…,
     * capped at 30s) until [ConnectOptions.maxReconnectAttempts] is reached.
     */
    private fun scheduleReconnect(address: String, attempt: Int) {
        val opts = options[address] ?: return
        val next = attempt + 1
        if (next > opts.maxReconnectAttempts) {
            logger.w(TAG, "Giving up reconnecting to $address after $attempt attempts")
            updateState(address) { it.copy(reconnectAttempt = 0) }
            return
        }
        val backoff = (1_000L shl (next - 1)).coerceAtMost(MAX_BACKOFF_MS)
        logger.i(TAG, "Reconnect attempt $next to $address in ${backoff}ms")
        updateState(address) { it.copy(reconnectAttempt = next) }
        connectJobs[address] = scope.launch(ioDispatcher) {
            delay(backoff)
            if (options[address]?.autoReconnect == true) runConnection(address, next)
        }
    }

    /** Returns the client if [address] is READY (or CONNECTED when [allowConnected]). */
    private fun readyClient(address: String, allowConnected: Boolean = false): BleGattClient {
        val state = _connections.value[address]?.state
        val ok = state == BleConnectionState.READY ||
                (allowConnected && (state == BleConnectionState.CONNECTED || state == BleConnectionState.DISCOVERING_SERVICES))
        if (!ok) throw BleException.NotConnected(address)
        return clients[address] ?: throw BleException.NotConnected(address)
    }

    /** Returns the single client for [address], creating it on first use. */
    private fun clientFor(address: String): BleGattClient =
        clients.getOrPut(address) { clientFactory.create(address) }

    /** Records a value in [DeviceConnection.latestValues] immediately (user-initiated ops). */
    private fun recordValue(address: String, value: CharacteristicValue) {
        updateState(address) { it.copy(latestValues = it.latestValues + (value.ref to value)) }
    }

    /** Resets per-link state while keeping identity and the last error. */
    private fun disconnectedState(current: DeviceConnection, errorMessage: String?) = current.copy(
        state = BleConnectionState.DISCONNECTED,
        services = emptyList(),
        subscriptions = emptyMap(),
        rssi = null,
        mtu = 23,
        errorMessage = errorMessage,
    )

    /** Atomically updates the state of one device. */
    private fun updateState(address: String, transform: (DeviceConnection) -> DeviceConnection) {
        _connections.update { all ->
            val current = all[address] ?: DeviceConnection(address)
            all + (address to transform(current))
        }
    }

    private companion object {
        const val TAG = "Connection"
        const val GATT_ERROR_RETRY_DELAY_MS = 600L
        const val VALUE_FLUSH_INTERVAL_MS = 100L
        const val MAX_BACKOFF_MS = 30_000L
    }
}
