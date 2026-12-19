package com.example.bleexplorer.data.repository

import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.data.bluetooth.BleAdvertisementParser
import com.example.bleexplorer.data.bluetooth.BleConnectionManager
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.model.BleScanResult
import com.example.bleexplorer.fakes.FakeBleGattClient
import com.example.bleexplorer.fakes.FakeBleScanner
import com.example.bleexplorer.fakes.FakeBluetoothStateMonitor
import com.example.bleexplorer.fakes.FakeTimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scanner behaviour of the repository: lifecycle, aggregation, throttling and failures. */
@OptIn(ExperimentalCoroutinesApi::class)
class BleRepositoryImplTest {

    private val scanner = FakeBleScanner()
    private val monitor = FakeBluetoothStateMonitor()
    private val clock = FakeTimeProvider()

    /** Builds a repository on the test scheduler. */
    private fun TestScope.repository(): BleRepositoryImpl {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val manager = BleConnectionManager({ FakeBleGattClient(it) }, DiagnosticLogger(), backgroundScope, dispatcher)
        return BleRepositoryImpl(scanner, manager, monitor, BleAdvertisementParser(), clock, DiagnosticLogger(), backgroundScope, dispatcher)
    }

    /** Advertisement with a complete local name. */
    private fun result(address: String, rssi: Int, name: String? = null) = BleScanResult(
        address = address,
        rssi = rssi,
        scanRecord = name?.let { byteArrayOf((it.length + 1).toByte(), 0x09) + it.toByteArray() } ?: ByteArray(0),
        isConnectable = true,
        timestampMillis = clock.now,
    )

    /** Verifies: scan starts and stops. */
    @Test
    fun `scan starts and stops`() = runTest {
        val repo = repository()
        assertTrue(repo.startScan(ScanMode.LOW_LATENCY, null).isSuccess)
        runCurrent()
        assertTrue(repo.scanStatus.value.isScanning)
        assertEquals(1, scanner.activeScans)
        repo.stopScan()
        runCurrent()
        assertFalse(repo.scanStatus.value.isScanning)
        assertEquals(0, scanner.activeScans)
    }

    /** Verifies: starting while scanning does not start a second scan. */
    @Test
    fun `starting while scanning does not start a second scan`() = runTest {
        val repo = repository()
        repo.startScan(ScanMode.BALANCED, null)
        runCurrent()
        repo.startScan(ScanMode.BALANCED, null)
        runCurrent()
        assertEquals(1, scanner.startCount)
    }

    /** Verifies: multiple advertisements update the same device. */
    @Test
    fun `multiple advertisements update the same device`() = runTest {
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, null)
        runCurrent()
        scanner.emit(result("11:22:33:44:55:66", -70, "Sensor"))
        scanner.emit(result("11:22:33:44:55:66", -50))
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        val device = repo.discoveredDevices.value.single()
        assertEquals(-50, device.rssi)
        assertEquals(2, device.advertisementCount)
        assertEquals("Sensor", device.name) // Name kept when a later packet omits it.
        repo.stopScan()
    }

    /** Verifies: devices without a name are listed as unknown. */
    @Test
    fun `devices without a name are listed as unknown`() = runTest {
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, null)
        runCurrent()
        scanner.emit(result("AA:AA:AA:AA:AA:AA", -80))
        advanceTimeBy(300)
        runCurrent()
        val device = repo.discoveredDevices.value.single()
        assertNull(device.name)
        assertTrue(device.isUnnamed)
        assertEquals("Unknown device", device.displayName)
        repo.stopScan()
    }

    /** Verifies: scan timeout stops the scan. */
    @Test
    fun `scan timeout stops the scan`() = runTest {
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, 10_000)
        runCurrent()
        advanceTimeBy(10_001)
        runCurrent()
        assertFalse(repo.scanStatus.value.isScanning)
        assertTrue(repo.scanStatus.value.stoppedByTimeout)
    }

    /** Verifies: permission failure is surfaced in scan status. */
    @Test
    fun `permission failure is surfaced in scan status`() = runTest {
        scanner.failWith = BleException.PermissionDenied("android.permission.BLUETOOTH_SCAN")
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, null)
        runCurrent()
        assertFalse(repo.scanStatus.value.isScanning)
        assertTrue(repo.scanStatus.value.errorMessage!!.contains("BLUETOOTH_SCAN"))
    }

    /** Verifies: scan failure code is surfaced. */
    @Test
    fun `scan failure code is surfaced`() = runTest {
        scanner.failWith = BleException.ScanFailed(2)
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, null)
        runCurrent()
        assertTrue(repo.scanStatus.value.errorMessage!!.contains("registered"))
    }

    /** Verifies: bluetooth off prevents scanning. */
    @Test
    fun `bluetooth off prevents scanning`() = runTest {
        monitor.availability.value = BluetoothAvailability.OFF
        val repo = repository()
        val result = repo.startScan(ScanMode.LOW_LATENCY, null)
        assertTrue(result.exceptionOrNull() is BleException.BluetoothDisabled)
        assertEquals(0, scanner.startCount)
    }

    /** Verifies: location services off on old android prevents scanning. */
    @Test
    fun `location services off on old android prevents scanning`() = runTest {
        monitor.locationEnabled = false
        val result = repository().startScan(ScanMode.LOW_LATENCY, null)
        assertTrue(result.exceptionOrNull() is BleException.LocationServicesDisabled)
    }

    /** Verifies: more than five starts in thirty seconds is throttled. */
    @Test
    fun `more than five starts in thirty seconds is throttled`() = runTest {
        val repo = repository()
        repeat(5) {
            assertTrue(repo.startScan(ScanMode.LOW_LATENCY, null).isSuccess)
            runCurrent()
            repo.stopScan()
            runCurrent()
            clock.now += 1_000
        }
        assertTrue(repo.startScan(ScanMode.LOW_LATENCY, null).exceptionOrNull() is BleException.ScanThrottled)
        clock.now += 30_000
        assertTrue(repo.startScan(ScanMode.LOW_LATENCY, null).isSuccess)
        repo.stopScan()
    }

    /** Verifies: clearing results empties the list. */
    @Test
    fun `clearing results empties the list`() = runTest {
        val repo = repository()
        repo.startScan(ScanMode.LOW_LATENCY, null)
        runCurrent()
        scanner.emit(result("AA:AA:AA:AA:AA:AA", -80))
        advanceTimeBy(300)
        runCurrent()
        repo.clearScanResults()
        assertTrue(repo.discoveredDevices.value.isEmpty())
        repo.stopScan()
    }
}
