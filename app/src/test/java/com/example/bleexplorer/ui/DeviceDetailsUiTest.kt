package com.example.bleexplorer.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.device.DeviceActions
import com.example.bleexplorer.presentation.device.DeviceDetailsContent
import com.example.bleexplorer.presentation.device.DeviceDetailsUiState
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the device details screen offers in each connection state. Tall, so nothing is scrolled out. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w400dp-h3000dp")
class DeviceDetailsUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val address = "AA:BB:CC:00:00:01"
    private val battery = BleConstants.uuid16(0x180F)

    /** Verifies: a disconnected device offers to connect and hides everything that needs a link. */
    @Test
    fun disconnectedDeviceOnlyOffersToConnect() {
        var connected = false
        show(state(BleConnectionState.DISCONNECTED), DeviceActions(onConnect = { connected = true }))

        compose.onNodeWithText("Read RSSI").assertDoesNotExist()
        compose.onNodeWithText("Link parameters").assertDoesNotExist()
        compose.onNodeWithText("Connect").performClick()

        assertTrue(connected)
    }

    /** Verifies: a failed connection says why and offers another try. */
    @Test
    fun failedConnectionExplainsWhyAndOffersReconnect() {
        var retried = false
        val failed = DeviceConnection(address, BleConnectionState.ERROR, errorMessage = "Connection timed out")
        show(DeviceDetailsUiState(address, connection = failed), DeviceActions(onConnect = { retried = true }))

        compose.onNodeWithText("Connection timed out").assertIsDisplayed()
        compose.onNodeWithText("Reconnect").performClick()

        assertTrue(retried)
    }

    /** Verifies: a connection attempt can be cancelled. */
    @Test
    fun connectingCanBeCancelled() {
        var cancelled = false
        show(state(BleConnectionState.CONNECTING), DeviceActions(onDisconnect = { cancelled = true }))
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(cancelled)
    }

    /** Verifies: signal strength is put into words as well as dBm. */
    @Test
    fun signalIsRatedInWords() {
        show(DeviceDetailsUiState(address, device = UiTestData.device(address, "Sensor", rssi = -60)))
        compose.onNodeWithContentDescription("Signal Good, -60 dBm").assertIsDisplayed()
    }

    /** Verifies: a ready device can negotiate the MTU that was typed. */
    @Test
    fun readyDeviceCanNegotiateTheMtu() {
        var requested: Int? = null
        show(state(BleConnectionState.READY), DeviceActions(onRequestMtu = { requested = it }))
        compose.onNodeWithText("Request").performClick()
        assertEquals(517, requested)
    }

    /** Verifies: screen readers read out the number in the MTU field and what it is. */
    @Test
    @Config(qualifiers = TALL)
    fun typedMtuIsSpoken() {
        show(state(BleConnectionState.READY))

        val spoken = compose.spokenTexts()

        assertEquals("MTU", spoken[spoken.indexOf("517") + 1])
    }

    /** Verifies: every row of an advertisement says what kind of data it holds, then whose it is. */
    @Test
    @Config(qualifiers = TALL)
    fun advertisedDataIsLabelled() {
        show(DeviceDetailsUiState(address, device = UiTestData.talkativeDevice))

        compose.onAllNodesWithText("Service").assertCountEquals(2)
        compose.onNodeWithText("Battery 0x180F").assertIsDisplayed()
        compose.onNodeWithText("Manufacturer").assertIsDisplayed()
        compose.onNodeWithText("Nordic Semiconductor: 01 02 03 04").assertIsDisplayed()
    }

    /** Verifies: the terminal is offered only when some characteristic can send data to the app. */
    @Test
    fun terminalNeedsANotifyingCharacteristic() {
        show(state(BleConnectionState.READY, service(CharacteristicProperty.READ)))
        compose.onNodeWithText("GATT services (1)").assertIsDisplayed()
        compose.onNodeWithText("Terminal").assertDoesNotExist()
    }

    /** Verifies: the terminal opens for a device that can notify. */
    @Test
    fun terminalOpensForANotifyingCharacteristic() {
        var opened = false
        show(
            state(BleConnectionState.READY, service(CharacteristicProperty.NOTIFY)),
            DeviceActions(onOpenTerminal = { opened = true }),
        )
        compose.onNodeWithText("Terminal").performClick()
        assertTrue(opened)
    }

    /** Verifies: a firmware update shows its progress and can be aborted. */
    @Test
    fun runningFirmwareUpdateShowsProgressAndCanBeAborted() {
        var aborted = false
        val update = DfuState.Running(address, "Uploading", percent = 42, speedKbps = 3.5f)
        show(state(BleConnectionState.DISCONNECTED).copy(dfu = update), DeviceActions(onAbortDfu = { aborted = true }))

        compose.onNodeWithText("42%").assertIsDisplayed()
        compose.onNodeWithText("Abort").performClick()

        assertTrue(aborted)
    }

    /** A battery service whose only characteristic has [property]. */
    private fun service(property: CharacteristicProperty): BleService =
        GattFixtures.service(battery, GattFixtures.characteristic(battery, BleConstants.uuid16(0x2A19), property))

    /** A device with the given connection state and services. */
    private fun state(state: BleConnectionState, vararg services: BleService) =
        DeviceDetailsUiState(address, connection = DeviceConnection(address, state, services.toList()))

    /** Shows the details, without decorative motion. */
    private fun show(state: DeviceDetailsUiState, actions: DeviceActions = DeviceActions()) = compose.setContent {
        BleExplorerTheme(reduceMotion = true) {
            val gatt = GattUiState(connectionState = state.connection.state, services = state.connection.services)
            DeviceDetailsContent(state, gatt, actions, GattActions())
        }
    }

    private companion object {
        /** Window that shows all cards at once. */
        const val TALL = "w360dp-h2000dp-mdpi"
    }
}
