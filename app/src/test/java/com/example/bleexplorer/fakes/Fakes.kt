package com.example.bleexplorer.fakes

import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.bluetooth.BluetoothStateMonitor
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.core.utils.TimeProvider
import com.example.bleexplorer.data.bluetooth.BleGattClient
import com.example.bleexplorer.data.bluetooth.BleScanner
import com.example.bleexplorer.data.bluetooth.LinkEvent
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleDescriptor
import com.example.bleexplorer.data.model.BleScanResult
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.core.constants.BleConstants
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.util.UUID

/** Controllable clock. */
class FakeTimeProvider(var now: Long = 1_000_000L) : TimeProvider {
    /** Returns [now]. */
    override fun nowMillis(): Long = now
}

/** Bluetooth state monitor whose state tests set directly. */
class FakeBluetoothStateMonitor(
    availability: BluetoothAvailability = BluetoothAvailability.ON,
    var locationEnabled: Boolean = true,
    override val locationServicesRequired: Boolean = false,
) : BluetoothStateMonitor {
    override val availability = MutableStateFlow(availability)
    override val bondEvents = MutableSharedFlow<Pair<String, BondState>>(extraBufferCapacity = 8)

    /** Returns [locationEnabled]. */
    override fun isLocationEnabled(): Boolean = locationEnabled

    /** Always NONE in tests. */
    override fun bondState(address: String): BondState = BondState.NONE

    /** No-op. */
    override fun refresh() = Unit
}

/**
 * Scanner fake: each scan returns a flow fed by [results]; [failWith] makes the next scan fail
 * immediately. Counts starts so tests can verify duplicate-scan prevention.
 */
class FakeBleScanner : BleScanner {
    var results = Channel<BleScanResult>(Channel.UNLIMITED)
    var failWith: BleException? = null
    var startCount = 0
    var activeScans = 0

    /** Emits queued results until cancelled. */
    override fun scan(mode: ScanMode): Flow<BleScanResult> = flow {
        startCount++
        failWith?.let { throw it }
        activeScans++
        try {
            for (r in results) emit(r)
        } finally {
            activeScans--
        }
    }

    /** Queues one advertisement. */
    fun emit(result: BleScanResult) {
        results.trySend(result)
    }
}

/**
 * In-memory GATT client. Behaviour is configured through public vars; every call is
 * recorded so tests can assert on the exact BLE operations performed.
 */
class FakeBleGattClient(override val address: String) : BleGattClient {
    val linkEventsFlow = MutableSharedFlow<LinkEvent>(extraBufferCapacity = 16)
    override val linkEvents: SharedFlow<LinkEvent> = linkEventsFlow
    val notificationsFlow = MutableSharedFlow<CharacteristicValue>(extraBufferCapacity = 64)
    override val notifications: SharedFlow<CharacteristicValue> = notificationsFlow
    override val mtu = MutableStateFlow(PayloadLimits.DEFAULT_MTU)

    var connectError: Throwable? = null
    var connectErrors: ArrayDeque<Throwable> = ArrayDeque()
    var services: List<BleService> = emptyList()
    var discoveryError: Throwable? = null
    var negotiatedMtu: ((Int) -> Int) = { it }
    var mtuError: Throwable? = null
    val readValues = mutableMapOf<CharacteristicRef, ByteArray>()
    val writes = mutableListOf<Triple<CharacteristicRef, ByteArray, WriteType>>()
    val cccdWrites = mutableListOf<Pair<CharacteristicRef, NotificationMode>>()
    var cccdError: Throwable? = null
    var rssi = -60
    var connectCalls = 0
    var disconnectCalls = 0
    var closeCalls = 0
    var bondRequested = false
    var connected = false

    /** Fails with the next queued error, else marks the link up and emits Connected. */
    override suspend fun connect(timeoutMs: Long) {
        connectCalls++
        connectErrors.removeFirstOrNull()?.let { throw it }
        connectError?.let { throw it }
        connected = true
        linkEventsFlow.tryEmit(LinkEvent.Connected)
    }

    /** Returns [services] or throws [discoveryError]. */
    override suspend fun discoverServices(): List<BleService> {
        discoveryError?.let { throw it }
        return services
    }

    /** Enforces READ support, then returns the configured value. */
    override suspend fun readCharacteristic(ref: CharacteristicRef): ByteArray {
        val c = find(ref)
        if (!c.canRead) throw BleException.UnsupportedOperation("read")
        return readValues[ref] ?: throw BleException.GattOperationFailed("Read", 2)
    }

    /** Enforces write type support and MTU limits, then records the write. */
    override suspend fun writeCharacteristic(ref: CharacteristicRef, data: ByteArray, writeType: WriteType) {
        val c = find(ref)
        if (writeType !in c.supportedWriteTypes) throw BleException.UnsupportedOperation(writeType.label)
        PayloadLimits.validate(data.size, mtu.value, writeType).getOrThrow()
        writes += Triple(ref, data, writeType)
    }

    /** Returns a disabled CCCD value. */
    override suspend fun readDescriptor(ref: CharacteristicRef, descriptorUuid: UUID): ByteArray = byteArrayOf(0x00, 0x00)

    /** Accepts any descriptor write. */
    override suspend fun writeDescriptor(ref: CharacteristicRef, descriptorUuid: UUID, data: ByteArray) = Unit

    /** Enforces property and CCCD presence like the real client, then records the CCCD write. */
    override suspend fun setNotificationMode(ref: CharacteristicRef, mode: NotificationMode) {
        val c = find(ref)
        if (mode == NotificationMode.NOTIFY && !c.canNotify) throw BleException.UnsupportedOperation("notifications")
        if (mode == NotificationMode.INDICATE && !c.canIndicate) throw BleException.UnsupportedOperation("indications")
        if (c.descriptors.none { it.uuid == BleConstants.CCCD_UUID }) throw BleException.AttributeNotFound("CCCD")
        cccdError?.let { throw it }
        cccdWrites += ref to mode
    }

    /** Returns the MTU chosen by [negotiatedMtu] or throws [mtuError]. */
    override suspend fun requestMtu(mtu: Int): Int {
        mtuError?.let { throw it }
        return negotiatedMtu(mtu).also { this.mtu.value = it }
    }

    /** Returns [rssi]. */
    override suspend fun readRssi(): Int = rssi

    /** Accepts every priority. */
    override suspend fun requestConnectionPriority(priority: ConnectionPriority) = Unit

    /** Records that pairing was requested. */
    override fun createBond(): Boolean {
        bondRequested = true
        return true
    }

    /** Marks the link down and emits a requested Disconnected event. */
    override suspend fun disconnect() {
        disconnectCalls++
        connected = false
        linkEventsFlow.tryEmit(LinkEvent.Disconnected(0, requested = true))
    }

    /** Counts close calls. */
    override fun close() {
        closeCalls++
        connected = false
    }

    /** Simulates an unexpected link loss (e.g. device out of range). */
    fun simulateLinkLoss(status: Int = 8) {
        connected = false
        linkEventsFlow.tryEmit(LinkEvent.Disconnected(status, requested = false))
    }

    /** Simulates a notification from the device. */
    fun simulateNotification(ref: CharacteristicRef, bytes: ByteArray, source: ValueSource = ValueSource.NOTIFICATION) {
        notificationsFlow.tryEmit(CharacteristicValue(ref, bytes, Instant.now(), source))
    }

    /** Looks up a characteristic in [services]. */
    private fun find(ref: CharacteristicRef): BleCharacteristic =
        services.flatMap { it.characteristics }.firstOrNull { it.ref == ref } ?: throw BleException.AttributeNotFound("Characteristic")
}

/** Builders for GATT test fixtures. */
object GattFixtures {
    /**
     * Creates a characteristic with optional CCCD.
     *
     * @return the characteristic.
     */
    fun characteristic(
        service: UUID,
        uuid: UUID,
        vararg properties: CharacteristicProperty,
        withCccd: Boolean = CharacteristicProperty.NOTIFY in properties || CharacteristicProperty.INDICATE in properties,
        instance: Int = 0,
    ): BleCharacteristic {
        val ref = CharacteristicRef(service, 0, uuid, instance)
        val descriptors = if (withCccd) listOf(BleDescriptor(BleConstants.CCCD_UUID, ref)) else emptyList()
        return BleCharacteristic(ref, properties.toSet(), descriptors)
    }

    /** Creates a primary service. */
    fun service(uuid: UUID, vararg characteristics: BleCharacteristic) = BleService(uuid, 0, true, characteristics.toList())
}
