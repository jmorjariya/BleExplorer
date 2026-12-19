package com.example.bleexplorer.data.nordic

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.local.PacketMode
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.fakes.GattFixtures
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Nordic UART Service detection, sending and receiving. */
class NordicUartManagerTest {

    private val address = "C0:FF:EE:00:00:01"
    private val nus = NordicUuidRegistry.NUS_SERVICE
    private val rx = GattFixtures.characteristic(nus, NordicUuidRegistry.NUS_RX_CHARACTERISTIC, CharacteristicProperty.WRITE, CharacteristicProperty.WRITE_WITHOUT_RESPONSE)
    private val tx = GattFixtures.characteristic(nus, NordicUuidRegistry.NUS_TX_CHARACTERISTIC, CharacteristicProperty.NOTIFY)
    private val nusService = GattFixtures.service(nus, rx, tx)

    /** Verifies: detects nus and identifies rx and tx. */
    @Test
    fun `detects nus and identifies rx and tx`() {
        val channel = NordicUartManager.findEndpoints(listOf(nusService))
        assertNotNull(channel)
        assertEquals(rx.ref, channel!!.write)
        assertEquals(tx.ref, channel.notify)
        assertEquals(WriteType.WITHOUT_RESPONSE, channel.writeType)
        assertEquals(NotificationMode.NOTIFY, channel.notificationMode)
        assertTrue(channel.isNordicUart)
    }

    /** Verifies: missing nus service is reported as absent. */
    @Test
    fun `missing nus service is reported as absent`() {
        val other = GattFixtures.service(BleConstants.uuid16(0x180F), GattFixtures.characteristic(BleConstants.uuid16(0x180F), BleConstants.uuid16(0x2A19), CharacteristicProperty.READ))
        assertNull(NordicUartManager.findEndpoints(listOf(other)))
        assertFalse(NordicServiceManager(mockk()).capabilities(listOf(other)).hasUart)
    }

    /** Verifies: nus uuid with wrong properties is not treated as uart. */
    @Test
    fun `nus uuid with wrong properties is not treated as uart`() {
        val badTx = GattFixtures.characteristic(nus, NordicUuidRegistry.NUS_TX_CHARACTERISTIC, CharacteristicProperty.READ)
        assertNull(NordicUartManager.findEndpoints(listOf(GattFixtures.service(nus, rx, badTx))))
    }

    /** Verifies: send splits long messages into mtu sized packets. */
    @Test
    fun `send splits long messages into mtu sized packets`() = runTest {
        val repo = mockk<BleRepository>()
        every { repo.connection(address) } returns flowOf(DeviceConnection(address, mtu = 23))
        coEvery { repo.writeCharacteristic(any(), any(), any(), any()) } returns Result.success(Unit)
        val manager = NordicUartManager(repo)
        val channel = NordicUartManager.findEndpoints(listOf(nusService))!!
        val data = ByteArray(50) { it.toByte() }
        assertEquals(3, manager.send(address, channel, data, PacketMode.SPLIT_BY_MTU).getOrThrow())
        coVerify(exactly = 1) { repo.writeCharacteristic(address, rx.ref, match { it.size == 20 && it[0] == 0.toByte() }, WriteType.WITHOUT_RESPONSE) }
        coVerify(exactly = 1) { repo.writeCharacteristic(address, rx.ref, match { it.size == 10 && it[0] == 40.toByte() }, WriteType.WITHOUT_RESPONSE) }
    }

    /** Verifies: single write mode rejects oversized data instead of truncating. */
    @Test
    fun `single write mode rejects oversized data instead of truncating`() = runTest {
        val repo = mockk<BleRepository>()
        every { repo.connection(address) } returns flowOf(DeviceConnection(address, mtu = 23))
        val manager = NordicUartManager(repo)
        val channel = NordicUartManager.findEndpoints(listOf(nusService))!!
        val result = manager.send(address, channel, ByteArray(30), PacketMode.SINGLE_WRITE)
        assertTrue(result.exceptionOrNull() is BleException.InvalidPayload)
        coVerify(exactly = 0) { repo.writeCharacteristic(any(), any(), any(), any()) }
    }

    /** Verifies: send stops at the first failed packet. */
    @Test
    fun `send stops at the first failed packet`() = runTest {
        val repo = mockk<BleRepository>()
        every { repo.connection(address) } returns flowOf(DeviceConnection(address, mtu = 23))
        coEvery { repo.writeCharacteristic(any(), any(), any(), any()) } returns Result.failure(BleException.UnexpectedDisconnection(8))
        val manager = NordicUartManager(repo)
        val channel = NordicUartManager.findEndpoints(listOf(nusService))!!
        assertTrue(manager.send(address, channel, ByteArray(60), PacketMode.SPLIT_BY_MTU).isFailure)
        coVerify(exactly = 1) { repo.writeCharacteristic(any(), any(), any(), any()) }
    }

    /** Verifies: open enables tx notifications. */
    @Test
    fun `open enables tx notifications`() = runTest {
        val repo = mockk<BleRepository>()
        every { repo.connection(address) } returns flowOf(DeviceConnection(address))
        coEvery { repo.setNotificationMode(address, tx.ref, NotificationMode.NOTIFY) } returns Result.success(Unit)
        val manager = NordicUartManager(repo)
        assertTrue(manager.open(address, NordicUartManager.findEndpoints(listOf(nusService))!!).isSuccess)
        coVerify { repo.setNotificationMode(address, tx.ref, NotificationMode.NOTIFY) }
    }

    /** Verifies: receive only yields tx data. */
    @Test
    fun `receive only yields tx data`() = runTest {
        val source = MutableSharedFlow<CharacteristicValue>()
        val repo = mockk<BleRepository>()
        every { repo.notifications(address) } returns source
        val manager = NordicUartManager(repo)
        val channel = NordicUartManager.findEndpoints(listOf(nusService))!!
        val received = mutableListOf<ByteArray>()
        val job = launch { manager.incoming(address, channel).take(1).toList().forEach { received += it.value } }
        runCurrent()
        source.emit(CharacteristicValue(rx.ref, byteArrayOf(9), Instant.now(), ValueSource.NOTIFICATION))
        source.emit(CharacteristicValue(tx.ref, "hi".toByteArray(), Instant.now(), ValueSource.NOTIFICATION))
        job.join()
        assertArrayEquals("hi".toByteArray(), received.single())
    }

    /** Verifies: capabilities detect secure dfu and smp separately. */
    @Test
    fun `capabilities detect secure dfu and smp separately`() {
        val dfu = GattFixtures.service(NordicUuidRegistry.SECURE_DFU_SERVICE, GattFixtures.characteristic(NordicUuidRegistry.SECURE_DFU_SERVICE, NordicUuidRegistry.BUTTONLESS_DFU_WITHOUT_BONDS, CharacteristicProperty.INDICATE))
        val smp = GattFixtures.service(NordicUuidRegistry.SMP_SERVICE)
        val caps = NordicServiceManager(mockk()).capabilities(listOf(dfu, smp))
        assertTrue(caps.supportsNordicDfu)
        assertTrue(caps.hasButtonlessDfu)
        assertTrue(caps.hasSmp)
        assertFalse(caps.hasUart)
    }
}
