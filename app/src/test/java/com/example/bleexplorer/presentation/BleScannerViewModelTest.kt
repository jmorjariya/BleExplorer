package com.example.bleexplorer.presentation

import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.domain.usecase.ConnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.DisconnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.StartScanUseCase
import com.example.bleexplorer.domain.usecase.StopScanUseCase
import com.example.bleexplorer.presentation.scanner.BleScannerViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** ViewModel wiring: scan toggling and error surfacing. */
@OptIn(ExperimentalCoroutinesApi::class)
class BleScannerViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val scanStatus = MutableStateFlow(ScanStatus())
    private val repository = mockk<BleRepository>(relaxed = true) {
        every { bluetoothAvailability } returns MutableStateFlow(BluetoothAvailability.ON)
        every { scanStatus } returns this@BleScannerViewModelTest.scanStatus
        every { discoveredDevices } returns MutableStateFlow(emptyList())
        every { connections } returns MutableStateFlow(emptyMap())
        every { locationServicesRequired } returns false
    }
    private val preferences = mockk<DevicePreferences> { every { permissionsRequested } returns MutableStateFlow(true) }
    private val startScan = mockk<StartScanUseCase>()
    private val stopScan = mockk<StopScanUseCase>(relaxed = true)

    /** Verifies: set up. */
    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    /** Verifies: tear down. */
    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Creates the ViewModel with mocked collaborators. */
    private fun viewModel() = BleScannerViewModel(repository, preferences, startScan, stopScan, mockk<ConnectDeviceUseCase>(), mockk<DisconnectDeviceUseCase>())

    /** Verifies: permission failure is shown as a message. */
    @Test
    fun `permission failure is shown as a message`() = runTest(dispatcher) {
        coEvery { startScan() } returns Result.failure(BleException.PermissionDenied("android.permission.BLUETOOTH_SCAN"))
        val vm = viewModel()
        val job = launch { vm.uiState.collect { } }
        vm.onStartScan()
        advanceUntilIdle()
        assertEquals("Missing permission: android.permission.BLUETOOTH_SCAN", vm.uiState.value.message)
        vm.onMessageShown()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.message)
        job.cancel()
    }

    /** Verifies: toggle stops a running scan. */
    @Test
    fun `toggle stops a running scan`() = runTest(dispatcher) {
        val vm = viewModel()
        val job = launch { vm.uiState.collect { } }
        scanStatus.value = ScanStatus(isScanning = true)
        advanceUntilIdle()
        vm.onToggleScan()
        verify { stopScan() }
        job.cancel()
    }
}
