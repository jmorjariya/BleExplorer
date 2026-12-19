package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.fakes.FakeBleGattClient
import com.example.bleexplorer.fakes.GattFixtures
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Connection state machine, reconnection and GATT operations, using a fake GATT client so
 * no Bluetooth hardware is needed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BleConnectionManagerTest {

    private val address = "AA:BB:CC:DD:EE:FF"
    private val serviceUuid = BleConstants.uuid16(0x180D)
    private val readable = GattFixtures.characteristic(serviceUuid, BleConstants.uuid16(0x2A38), CharacteristicProperty.READ)
    private val notifiable = GattFixtures.characteristic(serviceUuid, BleConstants.uuid16(0x2A37), CharacteristicProperty.NOTIFY)
    private val indicatable = GattFixtures.characteristic(serviceUuid, BleConstants.uuid16(0x2A05), CharacteristicProperty.INDICATE)
    private val writable = GattFixtures.characteristic(
        serviceUuid, BleConstants.uuid16(0x2A39), CharacteristicProperty.WRITE, CharacteristicProperty.WRITE_WITHOUT_RESPONSE,
    )
    private val fake = FakeBleGattClient(address).apply {
        services = listOf(GattFixtures.service(serviceUuid, readable, notifiable, indicatable, writable))
    }

    /** Builds a manager whose coroutines run on the test scheduler. */
    private fun TestScope.manager(): BleConnectionManager = BleConnectionManager(
        clientFactory = { fake },
        logger = DiagnosticLogger(),
        scope = backgroundScope,
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    /** Current state of the test device. */
    private fun BleConnectionManager.state() = connections.value[address]!!

    /** Verifies: successful connection discovers services and becomes ready. */
    @Test
    fun `successful connection discovers services and becomes ready`() = runTest {
        val manager = manager()
        assertTrue(manager.connect(address))
        assertEquals(BleConnectionState.CONNECTING, manager.state().state)
        runCurrent()
        assertEquals(BleConnectionState.READY, manager.state().state)
        assertEquals(1, manager.state().services.size)
        assertEquals(1, fake.connectCalls)
    }

    /** Verifies: failed connection ends in error and releases the client. */
    @Test
    fun `failed connection ends in error and releases the client`() = runTest {
        fake.connectError = BleException.ConnectionFailed(62)
        val manager = manager()
        manager.connect(address)
        runCurrent()
        assertEquals(BleConnectionState.ERROR, manager.state().state)
        assertTrue(manager.state().errorMessage!!.contains("62"))
        assertTrue(fake.closeCalls > 0)
    }

    /** Verifies: connection timeout is reported. */
    @Test
    fun `connection timeout is reported`() = runTest {
        fake.connectError = BleException.ConnectionTimeout(15_000)
        val manager = manager()
        manager.connect(address)
        runCurrent()
        assertEquals(BleConnectionState.ERROR, manager.state().state)
        assertTrue(manager.state().errorMessage!!.contains("timed out"))
    }

    /** Verifies: gatt error 133 is retried once. */
    @Test
    fun `gatt error 133 is retried once`() = runTest {
        fake.connectErrors.addLast(BleException.ConnectionFailed(133))
        val manager = manager()
        manager.connect(address)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(2, fake.connectCalls)
        assertEquals(BleConnectionState.READY, manager.state().state)
    }

    /** Verifies: second connect while connecting is ignored. */
    @Test
    fun `second connect while connecting is ignored`() = runTest {
        val manager = manager()
        assertTrue(manager.connect(address))
        assertFalse(manager.connect(address))
        runCurrent()
        assertEquals(1, fake.connectCalls)
    }

    /** Verifies: user disconnect returns to disconnected and clears services. */
    @Test
    fun `user disconnect returns to disconnected and clears services`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        manager.disconnect(address)
        runCurrent()
        assertEquals(BleConnectionState.DISCONNECTED, manager.state().state)
        assertTrue(manager.state().services.isEmpty())
        assertEquals(1, fake.disconnectCalls)
    }

    /** Verifies: unexpected disconnection is reported as error and clears subscriptions. */
    @Test
    fun `unexpected disconnection is reported as error and clears subscriptions`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        manager.setNotificationMode(address, notifiable.ref, NotificationMode.NOTIFY)
        fake.simulateLinkLoss(status = 8)
        runCurrent()
        assertEquals(BleConnectionState.ERROR, manager.state().state)
        assertTrue(manager.state().subscriptions.isEmpty())
        assertTrue(manager.state().errorMessage!!.contains("unexpectedly"))
    }

    /** Verifies: auto reconnect restores the connection after an unexpected drop. */
    @Test
    fun `auto reconnect restores the connection after an unexpected drop`() = runTest {
        val manager = manager()
        manager.connect(address, ConnectOptions(autoReconnect = true))
        runCurrent()
        fake.simulateLinkLoss()
        runCurrent()
        assertEquals(1, manager.state().reconnectAttempt)
        advanceTimeBy(1_100)
        runCurrent()
        assertEquals(BleConnectionState.READY, manager.state().state)
        assertEquals(2, fake.connectCalls)
    }

    /** Verifies: manual reconnect after error works. */
    @Test
    fun `manual reconnect after error works`() = runTest {
        fake.connectError = BleException.ConnectionFailed(62)
        val manager = manager()
        manager.connect(address)
        runCurrent()
        fake.connectError = null
        assertTrue(manager.connect(address))
        runCurrent()
        assertEquals(BleConnectionState.READY, manager.state().state)
    }

    /** Verifies: read records the value. */
    @Test
    fun `read records the value`() = runTest {
        fake.readValues[readable.ref] = byteArrayOf(0x01)
        val manager = manager()
        manager.connect(address)
        runCurrent()
        assertArrayEquals(byteArrayOf(0x01), manager.read(address, readable.ref))
        assertEquals(ValueSource.READ, manager.state().latestValues[readable.ref]!!.source)
    }

    /** Verifies: write sends exact bytes with requested type. */
    @Test
    fun `write sends exact bytes with requested type`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        manager.write(address, writable.ref, byteArrayOf(1, 2, 3), WriteType.WITHOUT_RESPONSE)
        val (ref, data, type) = fake.writes.single()
        assertEquals(writable.ref, ref)
        assertArrayEquals(byteArrayOf(1, 2, 3), data)
        assertEquals(WriteType.WITHOUT_RESPONSE, type)
    }

    /** Verifies: oversized write without response is rejected not truncated. */
    @Test
    fun `oversized write without response is rejected not truncated`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        val result = runCatching { manager.write(address, writable.ref, ByteArray(21), WriteType.WITHOUT_RESPONSE) }
        assertTrue(result.exceptionOrNull() is BleException.InvalidPayload)
        assertTrue(fake.writes.isEmpty())
    }

    /** Verifies: notification subscription is recorded only after cccd write succeeds. */
    @Test
    fun `notification subscription is recorded only after cccd write succeeds`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        fake.cccdError = BleException.GattOperationFailed("Descriptor write", 5)
        assertTrue(runCatching { manager.setNotificationMode(address, notifiable.ref, NotificationMode.NOTIFY) }.isFailure)
        assertTrue(manager.state().subscriptions.isEmpty())
        fake.cccdError = null
        manager.setNotificationMode(address, notifiable.ref, NotificationMode.NOTIFY)
        assertEquals(NotificationMode.NOTIFY, manager.state().subscriptions[notifiable.ref])
    }

    /** Verifies: indication subscription and unsupported mode. */
    @Test
    fun `indication subscription and unsupported mode`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        manager.setNotificationMode(address, indicatable.ref, NotificationMode.INDICATE)
        assertEquals(NotificationMode.INDICATE, manager.state().subscriptions[indicatable.ref])
        val wrong = runCatching { manager.setNotificationMode(address, indicatable.ref, NotificationMode.NOTIFY) }
        assertTrue(wrong.exceptionOrNull() is BleException.UnsupportedOperation)
        manager.setNotificationMode(address, indicatable.ref, NotificationMode.DISABLED)
        assertTrue(manager.state().subscriptions.isEmpty())
    }

    /** Verifies: notifications are batched into latest values. */
    @Test
    fun `notifications are batched into latest values`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        fake.simulateNotification(notifiable.ref, byteArrayOf(0x10))
        fake.simulateNotification(notifiable.ref, byteArrayOf(0x20))
        advanceTimeBy(150)
        runCurrent()
        assertArrayEquals(byteArrayOf(0x20), manager.state().latestValues[notifiable.ref]!!.value)
    }

    /** Verifies: mtu negotiation records requested and agreed values. */
    @Test
    fun `mtu negotiation records requested and agreed values`() = runTest {
        fake.negotiatedMtu = { 185 }
        val manager = manager()
        manager.connect(address)
        runCurrent()
        assertEquals(185, manager.requestMtu(address, 517))
        assertEquals(517, manager.state().requestedMtu)
        assertEquals(185, manager.state().mtu)
    }

    /** Verifies: mtu failure keeps previous mtu. */
    @Test
    fun `mtu failure keeps previous mtu`() = runTest {
        fake.mtuError = BleException.GattOperationFailed("MTU request", 6)
        val manager = manager()
        manager.connect(address)
        runCurrent()
        assertTrue(runCatching { manager.requestMtu(address, 247) }.isFailure)
        assertEquals(23, manager.state().mtu)
    }

    /** Verifies: operations fail when not connected. */
    @Test
    fun `operations fail when not connected`() = runTest {
        val manager = manager()
        val result = runCatching { manager.read(address, readable.ref) }
        assertTrue(result.exceptionOrNull() is BleException.NotConnected)
    }

    /** Verifies: rssi polling stops on disconnection. */
    @Test
    fun `rssi polling stops on disconnection`() = runTest {
        val manager = manager()
        manager.connect(address)
        runCurrent()
        manager.startRssiPolling(address, 500)
        runCurrent()
        assertEquals(-60, manager.state().rssi)
        fake.simulateLinkLoss()
        runCurrent()
        assertFalse(manager.isRssiPolling(address))
    }
}
