package com.example.bleexplorer.presentation

import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.data.nordic.NordicUuidRegistry
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.terminal.BleTerminalViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/** What the terminal does with typed text. */
@OptIn(ExperimentalCoroutinesApi::class)
class BleTerminalViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val address = "C0:FF:EE:00:00:01"
    private val nus = NordicUuidRegistry.NUS_SERVICE
    private val uartService = GattFixtures.service(
        nus,
        GattFixtures.characteristic(nus, NordicUuidRegistry.NUS_RX_CHARACTERISTIC, CharacteristicProperty.WRITE),
        GattFixtures.characteristic(nus, NordicUuidRegistry.NUS_TX_CHARACTERISTIC, CharacteristicProperty.NOTIFY),
    )
    private val connected = DeviceConnection(address, BleConnectionState.READY, listOf(uartService))
    private val uart = mockk<NordicUartManager> {
        coEvery { open(any(), any()) } returns Result.success(Unit)
        every { incoming(any(), any()) } returns flowOf()
        coEvery { send(any(), any(), any(), any()) } returns Result.success(1)
    }

    /** Verifies: set up. */
    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    /** Verifies: tear down. */
    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Verifies: invalid hex is refused with an explanation, so the input can be corrected. */
    @Test
    fun `invalid input is refused with an explanation`() = terminalTest(connected) { vm ->
        backgroundScope.launch { vm.uiState.collect { } }

        val accepted = vm.send("48 6G")
        runCurrent()

        assertFalse(accepted)
        assertNotNull(vm.uiState.value.message)
        coVerify(exactly = 0) { uart.send(any(), any(), any(), any()) }
    }

    /** Verifies: valid input is accepted and sent as bytes. */
    @Test
    fun `valid input is sent`() = terminalTest(connected) { vm ->
        val accepted = vm.send("48 69")
        runCurrent()

        assertTrue(accepted)
        coVerify(exactly = 1) { uart.send(address, any(), match { it.contentEquals("Hi".toByteArray()) }, any()) }
    }

    /** Verifies: without a channel nothing is sent and the input is refused. */
    @Test
    fun `input is refused without a channel`() = terminalTest(DeviceConnection(address)) { vm ->
        val accepted = vm.send("48 69")
        runCurrent()

        assertFalse(accepted)
        coVerify(exactly = 0) { uart.send(any(), any(), any(), any()) }
    }

    /** Verifies: the channels of a Microchip serial module, whose UUIDs all start alike, can be told apart. */
    @Test
    fun `channels whose uuids start alike have different labels`() {
        val service = UUID.fromString("49535343-FE7D-4AE5-8FA9-9FAFD205E455")
        val module = GattFixtures.service(
            service,
            GattFixtures.characteristic(service, UUID.fromString("49535343-8841-43F4-A8D4-ECBE34729BB3"), CharacteristicProperty.WRITE),
            GattFixtures.characteristic(service, UUID.fromString("49535343-1E4D-4BD9-BA61-23C647249616"), CharacteristicProperty.NOTIFY),
            GattFixtures.characteristic(service, UUID.fromString("49535343-6DAA-4D02-ABF6-19569ACA69FE"), CharacteristicProperty.NOTIFY),
        )
        terminalTest(connected.copy(services = listOf(module))) { vm ->
            backgroundScope.launch { vm.uiState.collect { } }
            runCurrent()

            val labels = vm.uiState.value.channelOptions.map { it.label }

            assertEquals(listOf("49535343-8841 → 49535343-1E4D", "49535343-8841 → 49535343-6DAA"), labels)
        }
    }

    /** Runs [test] with a terminal that is set to hex. */
    private fun terminalTest(
        connection: DeviceConnection,
        test: TestScope.(BleTerminalViewModel) -> Unit,
    ) = runTest(dispatcher) {
        val repository = mockk<BleRepository>(relaxed = true) { every { connection(address) } returns flowOf(connection) }
        val preferences = mockk<DevicePreferences> {
            coEvery { current() } returns AppSettings(terminalFormat = DataFormat.HEX)
        }
        val vm = BleTerminalViewModel(address, repository, uart, preferences, backgroundScope)
        try {
            runCurrent()
            test(vm)
        } finally {
            // Its timer would otherwise keep the test running forever.
            vm.viewModelScope.cancel()
        }
    }
}
