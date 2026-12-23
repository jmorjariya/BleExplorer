package com.example.bleexplorer.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattConnectionSettings
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.common.GattStatus
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.permissions.BlePermissions
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleDescriptor
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * [BleGattClient] built directly on `BluetoothGatt`.
 *
 * Threading: the public suspend functions only make non-blocking Binder calls and are
 * invoked from `Dispatchers.IO` by the connection manager. `BluetoothGattCallback` methods
 * arrive on a Binder thread and only complete deferreds or emit to buffered flows, so they
 * never block the stack.
 *
 * API levels: on Android 13+ (API 33) the value-carrying callbacks and the
 * `writeCharacteristic(char, value, type)` / `writeDescriptor(desc, value)` overloads are
 * used, which avoid the race of mutating shared `BluetoothGattCharacteristic.value`. The
 * deprecated variants are used only on older releases.
 */
@SuppressLint("MissingPermission") // Permissions are verified in connect() before any GATT use.
class AndroidBleGattClient(
    private val context: Context,
    override val address: String,
    private val logger: DiagnosticLogger,
    private val operationTimeoutMs: Long = BleConstants.DEFAULT_OPERATION_TIMEOUT_MS,
) : BleGattClient {

    private val _linkEvents = MutableSharedFlow<LinkEvent>(extraBufferCapacity = 8)
    override val linkEvents: SharedFlow<LinkEvent> = _linkEvents.asSharedFlow()

    /**
     * Notifications are emitted from the Binder thread with `tryEmit`, so the buffer must be
     * large enough to absorb bursts while collectors catch up. On overflow the oldest value
     * is dropped (and counted) rather than blocking the Bluetooth stack.
     */
    private val _notifications = MutableSharedFlow<CharacteristicValue>(
        extraBufferCapacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val notifications: SharedFlow<CharacteristicValue> = _notifications.asSharedFlow()

    private val _mtu = MutableStateFlow(PayloadLimits.DEFAULT_MTU)
    override val mtu: StateFlow<Int> = _mtu.asStateFlow()

    @Volatile
    private var gatt: BluetoothGatt? = null
    @Volatile
    private var queue = BleOperationQueue(operationTimeoutMs, logger)
    @Volatile
    private var connectResult: CompletableDeferred<Unit>? = null
    @Volatile
    private var disconnectResult: CompletableDeferred<Unit>? = null
    @Volatile
    private var disconnectRequested = false

    private val characteristics =
        ConcurrentHashMap<CharacteristicRef, BluetoothGattCharacteristic>()
    private val subscriptionModes = ConcurrentHashMap<CharacteristicRef, NotificationMode>()

    private val callback = object : BluetoothGattCallback() {

        /**
         * Handles link state changes. On disconnection the queue is closed (failing pending
         * operations), the native object is closed and subscriptions are forgotten.
         */
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) {
                // Event from a previous, already-replaced connection object.
                runCatching { g.close() }
                return
            }
            logger.d(TAG, "$address state=$newState status=${GattStatus.describe(status)}")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == GattStatus.SUCCESS) {
                connectResult?.complete(Unit)
                _linkEvents.tryEmit(LinkEvent.Connected)
                return
            }
            if (newState == BluetoothProfile.STATE_DISCONNECTED || status != GattStatus.SUCCESS) {
                handleLinkLoss(g, status)
            }
        }

        /** Completes (or fails) the pending service discovery. */
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status == GattStatus.SUCCESS) {
                queue.complete(GattOperationType.DISCOVER_SERVICES, null, Unit)
            } else {
                queue.fail(
                    GattOperationType.DISCOVER_SERVICES,
                    null,
                    BleException.ServiceDiscoveryFailed(status)
                )
            }
        }

        /** API 33+ read callback carrying the value directly. */
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            finishCharacteristicRead(c, value, status)
        }

        /** API ≤ 32 read callback; the value lives in the shared characteristic object. */
        @Deprecated("Used only below API 33")
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            status: Int
        ) {
            @Suppress("DEPRECATION")
            finishCharacteristicRead(c, c.value ?: ByteArray(0), status)
        }

        /** Completes a characteristic write (also called for write-without-response). */
        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            status: Int
        ) {
            val ref = c.toRef()
            if (status == GattStatus.SUCCESS) {
                queue.complete(GattOperationType.WRITE_CHARACTERISTIC, ref, Unit)
            } else {
                queue.fail(
                    GattOperationType.WRITE_CHARACTERISTIC,
                    ref,
                    BleException.GattOperationFailed("Write", status)
                )
            }
        }

        /** API 33+ notification/indication callback. */
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            c: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            emitNotification(c, value)
        }

        /** API ≤ 32 notification/indication callback. */
        @Deprecated("Used only below API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            emitNotification(c, c.value ?: ByteArray(0))
        }

        /** API 33+ descriptor read callback. */
        override fun onDescriptorRead(
            g: BluetoothGatt,
            d: BluetoothGattDescriptor,
            status: Int,
            value: ByteArray
        ) {
            finishDescriptorRead(d, value, status)
        }

        /** API ≤ 32 descriptor read callback. */
        @Deprecated("Used only below API 33")
        override fun onDescriptorRead(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            @Suppress("DEPRECATION")
            finishDescriptorRead(d, d.value ?: ByteArray(0), status)
        }

        /** Completes a descriptor write, including CCCD writes for notifications. */
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            val key = d.characteristic.toRef() to d.uuid
            if (status == GattStatus.SUCCESS) {
                queue.complete(GattOperationType.WRITE_DESCRIPTOR, key, Unit)
            } else {
                queue.fail(
                    GattOperationType.WRITE_DESCRIPTOR,
                    key,
                    BleException.GattOperationFailed("Descriptor write", status)
                )
            }
        }

        /**
         * Records MTU changes. Android 14+ may negotiate MTU on its own right after
         * connecting, so an unsolicited callback still updates [mtu].
         */
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == GattStatus.SUCCESS) {
                _mtu.value = mtu
                logger.i(TAG, "$address MTU is now $mtu")
                queue.complete(GattOperationType.REQUEST_MTU, null, mtu)
            } else {
                queue.fail(
                    GattOperationType.REQUEST_MTU,
                    null,
                    BleException.GattOperationFailed("MTU request", status)
                )
            }
        }

        /** Completes an RSSI read. */
        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (status == GattStatus.SUCCESS) {
                queue.complete(GattOperationType.READ_RSSI, null, rssi)
            } else {
                queue.fail(
                    GattOperationType.READ_RSSI,
                    null,
                    BleException.GattOperationFailed("RSSI read", status)
                )
            }
        }
    }

    /**
     * Connects with `autoConnect = false` (a direct, fast connection attempt) over the LE
     * transport. A dual-mode device would otherwise risk a BR/EDR connection.
     */
    override suspend fun connect(timeoutMs: Long) {
        val adapter =
            context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
                ?: throw BleException.BluetoothUnavailable()
        if (!adapter.isEnabled) throw BleException.BluetoothDisabled()
        BlePermissions.connectPermission()?.let {
            if (!BlePermissions.isGranted(context, it)) throw BleException.PermissionDenied(it)
        }
        if (!BluetoothAdapter.checkBluetoothAddress(address)) throw BleException.DeviceNotFound(
            address
        )

        close() // Never keep two native connections to the same device.
        val device: BluetoothDevice = adapter.getRemoteDevice(address)
        val result = CompletableDeferred<Unit>()
        connectResult = result
        disconnectRequested = false
        queue = BleOperationQueue(operationTimeoutMs, logger)
        _mtu.value = PayloadLimits.DEFAULT_MTU

        logger.i(TAG, "Connecting to $address")
        gatt = openGatt(device) ?: throw BleException.OperationRejected("Connect")
        try {
            withTimeout(timeoutMs) { result.await() }
        } catch (timeout: TimeoutCancellationException) {
            close()
            throw BleException.ConnectionTimeout(timeoutMs)
        } catch (cancelled: CancellationException) {
            close()
            throw cancelled
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    /**
     * Opens the native connection with the API appropriate for the running release.
     *
     * Android 17 (API 37) introduced `BluetoothGattConnectionSettings` and deprecated the
     * `connectGatt(Context, …)` overloads. Both paths request a direct (non-auto) LE
     * connection and leave MTU negotiation to the app, so behaviour is identical. Callbacks
     * run on the Binder thread via a direct executor, matching the legacy behaviour; they
     * never block.
     *
     * @param device remote device.
     * @return the native GATT object, or `null` if Android refused.
     */
    private fun openGatt(device: BluetoothDevice): BluetoothGatt? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            val settings = BluetoothGattConnectionSettings.Builder()
                .setAutoConnectEnabled(false)
                .setTransport(BluetoothDevice.TRANSPORT_LE)
                .setAutomaticMtuEnabled(false)
                .build()
            device.connectGatt(settings, { it.run() }, callback)
        } else {
            @Suppress("DEPRECATION")
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        }

    /** Runs discovery through the queue, then maps the native database to models. */
    override suspend fun discoverServices(): List<BleService> {
        val g = requireGatt()
        queue.execute<Unit>(
            GattOperationType.DISCOVER_SERVICES,
            timeoutMs = BleConstants.SERVICE_DISCOVERY_TIMEOUT_MS
        ) {
            if (!g.discoverServices()) throw BleException.OperationRejected("Service discovery")
        }
        characteristics.clear()
        return g.services.map { it.toModel() }
    }

    /** Validates READ support, then reads through the queue. */
    override suspend fun readCharacteristic(ref: CharacteristicRef): ByteArray {
        val g = requireGatt()
        val c = requireCharacteristic(ref)
        if (c.properties and BluetoothGattCharacteristic.PROPERTY_READ == 0) throw BleException.UnsupportedOperation(
            "read"
        )
        return queue.execute(GattOperationType.READ_CHARACTERISTIC, ref) {
            if (!g.readCharacteristic(c)) throw BleException.OperationRejected("Read")
        }
    }

    /** Validates property and size, then writes using the API appropriate for this release. */
    override suspend fun writeCharacteristic(
        ref: CharacteristicRef,
        data: ByteArray,
        writeType: WriteType
    ) {
        val g = requireGatt()
        val c = requireCharacteristic(ref)
        val required = when (writeType) {
            WriteType.WITH_RESPONSE -> BluetoothGattCharacteristic.PROPERTY_WRITE
            WriteType.WITHOUT_RESPONSE -> BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        }
        if (c.properties and required == 0) throw BleException.UnsupportedOperation(writeType.label.lowercase())
        PayloadLimits.validate(data.size, _mtu.value, writeType).getOrThrow()
        val androidType = when (writeType) {
            WriteType.WITH_RESPONSE -> BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            WriteType.WITHOUT_RESPONSE -> BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        queue.execute<Unit>(GattOperationType.WRITE_CHARACTERISTIC, ref) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val code = g.writeCharacteristic(c, data, androidType)
                if (code != BluetoothStatusCodes.SUCCESS) throw BleException.OperationRejected(
                    "Write",
                    "status code $code"
                )
            } else {
                @Suppress("DEPRECATION")
                c.writeType = androidType
                @Suppress("DEPRECATION")
                c.value = data
                @Suppress("DEPRECATION")
                if (!g.writeCharacteristic(c)) throw BleException.OperationRejected("Write")
            }
        }
    }

    /** Reads a descriptor through the queue. */
    override suspend fun readDescriptor(ref: CharacteristicRef, descriptorUuid: UUID): ByteArray {
        val g = requireGatt()
        val d = requireCharacteristic(ref).getDescriptor(descriptorUuid)
            ?: throw BleException.AttributeNotFound("Descriptor $descriptorUuid")
        return queue.execute(GattOperationType.READ_DESCRIPTOR, ref to descriptorUuid) {
            if (!g.readDescriptor(d)) throw BleException.OperationRejected("Descriptor read")
        }
    }

    /** Writes a descriptor through the queue. */
    override suspend fun writeDescriptor(
        ref: CharacteristicRef,
        descriptorUuid: UUID,
        data: ByteArray
    ) {
        val g = requireGatt()
        val d = requireCharacteristic(ref).getDescriptor(descriptorUuid)
            ?: throw BleException.AttributeNotFound("Descriptor $descriptorUuid")
        queue.execute<Unit>(GattOperationType.WRITE_DESCRIPTOR, ref to descriptorUuid) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val code = g.writeDescriptor(d, data)
                if (code != BluetoothStatusCodes.SUCCESS) throw BleException.OperationRejected(
                    "Descriptor write",
                    "status code $code"
                )
            } else {
                @Suppress("DEPRECATION")
                d.value = data
                @Suppress("DEPRECATION")
                if (!g.writeDescriptor(d)) throw BleException.OperationRejected("Descriptor write")
            }
        }
    }

    /**
     * Two-step subscription:
     * 1. `setCharacteristicNotification` registers the callback *locally* in Android.
     * 2. The CCCD is written on the *remote* device; only its acknowledgement means the
     *    peripheral will actually send updates.
     * If step 2 fails, step 1 is rolled back so local and remote state stay consistent.
     */
    override suspend fun setNotificationMode(ref: CharacteristicRef, mode: NotificationMode) {
        val g = requireGatt()
        val c = requireCharacteristic(ref)
        val properties = CharacteristicProperty.fromBits(c.properties)
        when (mode) {
            NotificationMode.NOTIFY -> if (CharacteristicProperty.NOTIFY !in properties) throw BleException.UnsupportedOperation(
                "notifications"
            )

            NotificationMode.INDICATE -> if (CharacteristicProperty.INDICATE !in properties) throw BleException.UnsupportedOperation(
                "indications"
            )

            NotificationMode.DISABLED -> Unit
        }
        if (c.getDescriptor(BleConstants.CCCD_UUID) == null) {
            throw BleException.AttributeNotFound("Client Characteristic Configuration Descriptor")
        }
        val enable = mode != NotificationMode.DISABLED
        if (!g.setCharacteristicNotification(
                c,
                enable
            )
        ) throw BleException.OperationRejected("Notification registration")
        try {
            writeDescriptor(ref, BleConstants.CCCD_UUID, cccdValue(mode))
        } catch (error: Throwable) {
            if (enable) runCatching { g.setCharacteristicNotification(c, false) }
            throw error
        }
        if (enable) subscriptionModes[ref] = mode else subscriptionModes.remove(ref)
    }

    /** Requests an MTU through the queue; the agreed value arrives in `onMtuChanged`. */
    override suspend fun requestMtu(mtu: Int): Int {
        val g = requireGatt()
        val target = mtu.coerceIn(PayloadLimits.DEFAULT_MTU, PayloadLimits.MAX_MTU)
        return queue.execute(GattOperationType.REQUEST_MTU) {
            if (!g.requestMtu(target)) throw BleException.OperationRejected("MTU request")
        }
    }

    /** Reads the link RSSI through the queue. */
    override suspend fun readRssi(): Int {
        val g = requireGatt()
        return queue.execute(GattOperationType.READ_RSSI) {
            if (!g.readRemoteRssi()) throw BleException.OperationRejected("RSSI read")
        }
    }

    /** Requests a connection priority; Android gives no completion callback for this. */
    override suspend fun requestConnectionPriority(priority: ConnectionPriority) {
        val g = requireGatt()
        val value = when (priority) {
            ConnectionPriority.BALANCED -> BluetoothGatt.CONNECTION_PRIORITY_BALANCED
            ConnectionPriority.HIGH -> BluetoothGatt.CONNECTION_PRIORITY_HIGH
            ConnectionPriority.LOW_POWER -> BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER
        }
        val accepted = queue.runExclusive { g.requestConnectionPriority(value) }
        if (!accepted) throw BleException.OperationRejected(GattOperationType.CONNECTION_PRIORITY.label)
    }

    /** Starts system pairing; Android shows its own confirmation UI. */
    override fun createBond(): Boolean {
        val adapter =
            context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
                ?: return false
        return BlePermissions.canConnect(context) && runCatching { adapter.getRemoteDevice(address).createBond() }.getOrDefault(false)
    }

    /**
     * Asks the stack to disconnect and waits up to two seconds for confirmation. If the
     * callback never comes (it occasionally does not on some Android builds) the resources
     * are released anyway and a synthetic disconnect event is emitted.
     */
    override suspend fun disconnect() {
        val g = gatt ?: return
        disconnectRequested = true
        val done = CompletableDeferred<Unit>()
        disconnectResult = done
        logger.i(TAG, "Disconnecting from $address")
        g.disconnect()
        if (withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { done.await() } == null) {
            handleLinkLoss(g, GattStatus.SUCCESS)
        }
    }

    /** Closes the native object and fails anything still queued. */
    override fun close() {
        val g = gatt ?: return
        gatt = null
        queue.close(BleException.OperationCancelled("Operation"))
        characteristics.clear()
        subscriptionModes.clear()
        runCatching { g.close() }
    }

    /**
     * Common teardown for any link loss: fail pending work, release the native object,
     * resolve waiters and publish a [LinkEvent.Disconnected].
     */
    private fun handleLinkLoss(g: BluetoothGatt, status: Int) {
        if (gatt !== g) return
        val requested = disconnectRequested
        val reason = if (requested) {
            BleException.OperationCancelled("Operation")
        } else {
            BleException.UnexpectedDisconnection(status)
        }
        connectResult?.takeIf { !it.isCompleted }
            ?.completeExceptionally(BleException.ConnectionFailed(status))
        queue.close(reason)
        gatt = null
        characteristics.clear()
        subscriptionModes.clear()
        runCatching { g.close() }
        disconnectResult?.complete(Unit)
        _linkEvents.tryEmit(LinkEvent.Disconnected(status, requested))
    }

    /** Routes a read result to the queue. */
    private fun finishCharacteristicRead(
        c: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int
    ) {
        val ref = c.toRef()
        if (status == GattStatus.SUCCESS) {
            queue.complete(GattOperationType.READ_CHARACTERISTIC, ref, value.copyOf())
        } else {
            queue.fail(
                GattOperationType.READ_CHARACTERISTIC,
                ref,
                BleException.GattOperationFailed("Read", status)
            )
        }
    }

    /** Routes a descriptor read result to the queue. */
    private fun finishDescriptorRead(d: BluetoothGattDescriptor, value: ByteArray, status: Int) {
        val key = d.characteristic.toRef() to d.uuid
        if (status == GattStatus.SUCCESS) {
            queue.complete(GattOperationType.READ_DESCRIPTOR, key, value.copyOf())
        } else {
            queue.fail(
                GattOperationType.READ_DESCRIPTOR,
                key,
                BleException.GattOperationFailed("Descriptor read", status)
            )
        }
    }

    /** Publishes an incoming notification/indication without blocking the Binder thread. */
    private fun emitNotification(c: BluetoothGattCharacteristic, value: ByteArray) {
        val ref = c.toRef()
        val source =
            if (subscriptionModes[ref] == NotificationMode.INDICATE) ValueSource.INDICATION else ValueSource.NOTIFICATION
        _notifications.tryEmit(CharacteristicValue(ref, value.copyOf(), Instant.now(), source))
    }

    /** Returns the live `BluetoothGatt` or throws [BleException.NotConnected]. */
    private fun requireGatt(): BluetoothGatt = gatt ?: throw BleException.NotConnected(address)

    /** Looks up the native characteristic for [ref]. */
    private fun requireCharacteristic(ref: CharacteristicRef): BluetoothGattCharacteristic =
        characteristics[ref]
            ?: throw BleException.AttributeNotFound("Characteristic ${ref.characteristicUuid}")

    /** Builds the stable reference for a native characteristic. */
    private fun BluetoothGattCharacteristic.toRef() = CharacteristicRef(
        serviceUuid = service.uuid,
        serviceInstanceId = service.instanceId,
        characteristicUuid = uuid,
        characteristicInstanceId = instanceId,
    )

    /** Maps a native service (recursively indexing its characteristics) to a model. */
    private fun BluetoothGattService.toModel(): BleService = BleService(
        uuid = uuid,
        instanceId = instanceId,
        isPrimary = type == BluetoothGattService.SERVICE_TYPE_PRIMARY,
        characteristics = characteristics.map { native ->
            val ref = native.toRef()
            this@AndroidBleGattClient.characteristics[ref] = native
            BleCharacteristic(
                ref = ref,
                properties = CharacteristicProperty.fromBits(native.properties),
                descriptors = native.descriptors.map { BleDescriptor(it.uuid, ref) },
            )
        },
        includedServiceUuids = includedServices.map { it.uuid },
    )

    /** CCCD payload for a mode. */
    private fun cccdValue(mode: NotificationMode): ByteArray = CccdValues.forMode(mode)

    private companion object {
        const val TAG = "GATT"
        const val DISCONNECT_TIMEOUT_MS = 2_000L
    }
}

/** Pure mapping from [NotificationMode] to CCCD bytes, kept separate for unit testing. */
object CccdValues {
    /**
     * Returns the two-byte little-endian CCCD value for [mode].
     *
     * @param mode desired subscription.
     * @return `01 00` for notify, `02 00` for indicate, `00 00` to disable.
     */
    fun forMode(mode: NotificationMode): ByteArray = when (mode) {
        NotificationMode.NOTIFY -> BleConstants.CCCD_ENABLE_NOTIFICATION.copyOf()
        NotificationMode.INDICATE -> BleConstants.CCCD_ENABLE_INDICATION.copyOf()
        NotificationMode.DISABLED -> BleConstants.CCCD_DISABLE.copyOf()
    }
}
