package com.example.bleexplorer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.data.nordic.SerialChannel
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattExplorerContent
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.presentation.gatt.TimestampFormatter
import com.example.bleexplorer.presentation.gatt.key
import com.example.bleexplorer.presentation.terminal.ConnectedDevice
import com.example.bleexplorer.presentation.terminal.MessageDirection
import com.example.bleexplorer.presentation.terminal.TerminalActions
import com.example.bleexplorer.presentation.terminal.TerminalContent
import com.example.bleexplorer.presentation.terminal.TerminalHomeContent
import com.example.bleexplorer.presentation.terminal.TerminalMessage
import com.example.bleexplorer.presentation.terminal.TerminalUiState
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

/** GATT explorer expansion, operation visibility and terminal rendering. */
@RunWith(AndroidJUnit4::class)
class GattAndTerminalUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val battery = BleConstants.uuid16(0x180F)
    private val level = GattFixtures.characteristic(battery, BleConstants.uuid16(0x2A19), CharacteristicProperty.READ)
    private val service = GattFixtures.service(battery, level)

    /** Verifies: service expands to show characteristics and only supported actions. */
    @Test
    fun serviceExpandsToShowCharacteristicsAndOnlySupportedActions() {
        var state by mutableStateOf(GattUiState(connectionState = BleConnectionState.READY, services = listOf(service)))
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                GattExplorerContent(state, GattActions(onToggleService = { key -> state = state.copy(expandedServices = state.expandedServices + key) }))
            }
        }
        compose.onNodeWithText("Battery").assertIsDisplayed()
        compose.onNodeWithText("Battery Level").assertDoesNotExist()
        compose.onNodeWithTag("service-${service.uuid}").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Battery Level").assertIsDisplayed()
        // "Read" appears as a property badge and as the action button; check the button.
        compose.onNode(hasText("Read") and hasClickAction()).assertIsDisplayed()
        // Read-only characteristic: no write or subscription actions offered.
        compose.onNodeWithText("Write").assertDoesNotExist()
        compose.onNodeWithText("Enable notifications").assertDoesNotExist()
        compose.onNodeWithText("Enable indications").assertDoesNotExist()
    }

    /** Verifies: latest value is shown in selected format. */
    @Test
    fun latestValueIsShownInSelectedFormat() {
        val value = CharacteristicValue(level.ref, byteArrayOf(0x48, 0x69), Instant.now(), ValueSource.READ)
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                GattExplorerContent(
                    GattUiState(
                        connectionState = BleConnectionState.READY,
                        services = listOf(service),
                        expandedServices = setOf(service.key()),
                        latestValues = mapOf(level.ref to value),
                        formats = mapOf(level.ref to DataFormat.ASCII),
                    ),
                    GattActions(),
                )
            }
        }
        compose.onNodeWithTag("value-${level.uuid}").assertExists().assertTextEquals("Hi")
    }

    /** Verifies: a value of one byte is not counted in the plural. */
    @Test
    fun oneByteIsSingular() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                GattExplorerContent(UiTestData.gatt(value = byteArrayOf(7)), GattActions())
            }
        }
        val time = TimestampFormatter.format(Instant.EPOCH)
        compose.onNodeWithText("Notification · $time · 1 byte").assertExists()
    }

    /** Verifies: not connected shows empty state. */
    @Test
    fun notConnectedShowsEmptyState() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) { GattExplorerContent(GattUiState(), GattActions()) }
        }
        compose.onNodeWithText("Not connected").assertIsDisplayed()
    }

    /** Verifies: connection indicator updates with state. */
    @Test
    fun connectionIndicatorUpdatesWithState() {
        var state by mutableStateOf(BleConnectionState.CONNECTING)
        compose.setContent { BleExplorerTheme(dynamicColor = false, reduceMotion = true) { ConnectionStatusIndicator(state) } }
        compose.onNodeWithText("Connecting…").assertIsDisplayed()
        state = BleConnectionState.READY
        compose.waitForIdle()
        compose.onNodeWithText("Ready").assertIsDisplayed()
    }

    /** Verifies: terminal shows incoming and outgoing messages. */
    @Test
    fun terminalShowsIncomingAndOutgoingMessages() {
        val nusTx = GattFixtures.characteristic(BleConstants.uuid16(0x1234), BleConstants.uuid16(0x5678), CharacteristicProperty.NOTIFY)
        val messages = listOf(
            TerminalMessage(1, MessageDirection.OUTGOING, "ping".toByteArray(), timestamp = Instant.now()),
            TerminalMessage(2, MessageDirection.INCOMING, "pong".toByteArray(), timestamp = Instant.now()),
            TerminalMessage(3, MessageDirection.INFO, text = "Nordic UART Service connected", timestamp = Instant.now()),
        )
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                TerminalContent(
                    TerminalUiState(address = "AA:BB", connectionState = BleConnectionState.READY, messages = messages, channel = com.example.bleexplorer.data.nordic.SerialChannel(nusTx.ref, nusTx.ref, com.example.bleexplorer.data.model.WriteType.WITH_RESPONSE, com.example.bleexplorer.data.model.NotificationMode.NOTIFY, true)),
                    onBack = null,
                    onMessageShown = {},
                    actions = TerminalActions(),
                )
            }
        }
        compose.onNodeWithText("ping").assertIsDisplayed()
        compose.onNodeWithText("pong").assertIsDisplayed()
        compose.onNodeWithText("Nordic UART Service connected", substring = true).assertIsDisplayed()
    }

    /** Verifies: a full log, which no longer gets longer, still follows the newest line. */
    @Test
    fun fullLogStillFollowsTheNewestLine() {
        val lines = (1L..41L).map { TerminalMessage(it, MessageDirection.INCOMING, "line $it".toByteArray(), timestamp = Instant.now()) }
        var state by mutableStateOf(openTerminal(*lines.dropLast(1).toTypedArray()))
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) { TerminalContent(state, onBack = null, onMessageShown = {}, actions = TerminalActions()) }
        }
        compose.onNodeWithText("line 40").assertIsDisplayed()

        state = state.copy(messages = lines.drop(1))

        compose.onNodeWithText("line 41").assertIsDisplayed()
    }

    /** Verifies: a short log starts at the top, with the oldest line first. */
    @Test
    @Config(qualifiers = "w411dp-h914dp")
    fun shortLogStartsAtTheTopWithTheOldestLine() {
        val lines = (1L..2L).map { TerminalMessage(it, MessageDirection.INCOMING, "line $it".toByteArray(), timestamp = Instant.now()) }
        showTerminal(openTerminal(*lines.toTypedArray()))

        val list = compose.onNodeWithTag("terminalMessages").getUnclippedBoundsInRoot()
        val (first, second) = listOf("line 1", "line 2").map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() }

        assertTrue("line 1 at $first, line 2 at $second", first.bottom <= second.top)
        assertTrue("$first to $second in a list at $list", first.top - list.top < list.bottom - second.bottom)
    }

    /** Verifies: only characteristics with an active subscription are marked live. */
    @Test
    fun subscribedCharacteristicIsMarkedLive() {
        val rate = GattFixtures.characteristic(battery, BleConstants.uuid16(0x2A37), CharacteristicProperty.NOTIFY)
        val service = GattFixtures.service(battery, rate)
        var state by mutableStateOf(GattUiState(connectionState = BleConnectionState.READY, services = listOf(service), expandedServices = setOf(service.key())))
        compose.setContent { BleExplorerTheme(reduceMotion = true) { GattExplorerContent(state, GattActions()) } }
        compose.onNodeWithText("Live").assertDoesNotExist()

        state = state.copy(subscriptions = mapOf(rate.ref to NotificationMode.NOTIFY))

        compose.onNodeWithText("Live").assertIsDisplayed()
    }

    /** Verifies: an open terminal without traffic says what to do instead of staying blank. */
    @Test
    fun openTerminalWithoutMessagesExplainsWhatToDo() {
        showTerminal(openTerminal())
        compose.onNodeWithText("No messages yet").assertIsDisplayed()
    }

    /** Verifies: direction is spoken in words, and copying passes on the shown text. */
    @Test
    fun messageDirectionIsNamedAndTextCanBeCopied() {
        var copied: String? = null
        val message = TerminalMessage(1, MessageDirection.INCOMING, "pong".toByteArray(), timestamp = Instant.now())
        showTerminal(openTerminal(message), TerminalActions(onCopy = { copied = it }))

        compose.onNodeWithContentDescription("Received").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sent").assertDoesNotExist()
        compose.onNodeWithContentDescription("Copy message").performClick()

        assertEquals("pong", copied)
    }

    /** Verifies: the log can be exported from the options menu once there is something in it. */
    @Test
    fun logCanBeExportedFromTheMenu() {
        var exported = false
        val message = TerminalMessage(1, MessageDirection.INFO, text = "Connected", timestamp = Instant.now())
        showTerminal(openTerminal(message), TerminalActions(onExport = { exported = true }))

        compose.onNodeWithContentDescription("Terminal options").performClick()
        compose.onNodeWithText("Export log").performClick()

        assertTrue(exported)
    }

    /** Verifies: a connected device on the terminal tab opens its terminal. */
    @Test
    fun terminalTabOpensTheChosenDevice() {
        var opened: String? = null
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                TerminalHomeContent(listOf(ConnectedDevice("AA:BB", "Sensor", hasNus = true)), onOpen = { opened = it })
            }
        }
        compose.onNodeWithText("Nordic UART").assertIsDisplayed()
        compose.onNodeWithText("Sensor").performClick()
        assertEquals("AA:BB", opened)
    }

    /** Verifies: the UUIDs in use are shown for the Nordic UART Service too. */
    @Test
    fun terminalNamesTheChannelInUse() {
        showTerminal(openTerminal())
        compose.onNodeWithText("Service 0x1234 · TX→ 0x5678 · RX← 0x5678").assertIsDisplayed()
    }

    /** Verifies: long UUIDs are cut to the part that tells them apart, instead of wherever space runs out. */
    @Test
    fun terminalShortensLongChannelUuids() {
        showTerminal(UiTestData.terminal())
        compose.onNodeWithText("Service 6E400001 · TX→ 6E400002 · RX← 6E400003").assertIsDisplayed()
    }

    /** Verifies: the UUIDs of a Microchip serial module, which all start alike, can still be told apart. */
    @Test
    fun terminalTellsUuidsApartThatStartAlike() {
        val service = UUID.fromString("49535343-FE7D-4AE5-8FA9-9FAFD205E455")
        val input = GattFixtures.characteristic(service, UUID.fromString("49535343-8841-43F4-A8D4-ECBE34729BB3"), CharacteristicProperty.WRITE)
        val output = GattFixtures.characteristic(service, UUID.fromString("49535343-1E4D-4BD9-BA61-23C647249616"), CharacteristicProperty.NOTIFY)
        val channel = SerialChannel(input.ref, output.ref, WriteType.WITH_RESPONSE, NotificationMode.NOTIFY, isNordicUart = false)

        showTerminal(UiTestData.terminal().copy(channel = channel))

        compose.onNodeWithText("Service 49535343-FE7D · TX→ 49535343-8841 · RX← 49535343-1E4D").assertIsDisplayed()
    }

    /** Verifies: a connected device says so in words, not only with a coloured ring. */
    @Test
    fun terminalTabShowsTheConnectionInWords() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) { TerminalHomeContent(listOf(ConnectedDevice("AA:BB", "Sensor", hasNus = true)), onOpen = {}) }
        }
        compose.onNodeWithText("Ready").assertIsDisplayed()
    }

    /** Verifies: with a screen reader, one swipe leads from one connected device to the next. */
    @Test
    fun connectedDeviceIsOneStopForScreenReaders() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) { TerminalHomeContent(listOf(ConnectedDevice("AA:BB", "Sensor", hasNus = true)), onOpen = {}) }
        }

        val stops = compose.accessibilityNodes().values.filter { it.isScreenReaderFocusable }

        assertEquals(1, stops.size)
        assertTrue("Connection: Ready" in compose.spokenTexts())
    }

    /** Verifies: input that cannot be sent, such as hex with a typo, stays there to be corrected. */
    @Test
    fun rejectedInputStaysInTheField() {
        showTerminal(openTerminal(), TerminalActions(onSend = { false }))
        compose.onNodeWithTag("terminalInput").performTextInput("48 6G")

        compose.onNodeWithContentDescription("Send").performClick()

        compose.onNodeWithTag("terminalInput").assert(hasText("48 6G"))
    }

    /** Verifies: input that was sent makes room for the next message. */
    @Test
    fun sentInputIsCleared() {
        var sent: String? = null
        showTerminal(openTerminal(), TerminalActions(onSend = { sent = it; true }))
        compose.onNodeWithTag("terminalInput").performTextInput("ping")

        compose.onNodeWithContentDescription("Send").performClick()

        assertEquals("ping", sent)
        compose.onNodeWithText("ping").assertDoesNotExist()
    }

    /** An open terminal on a channel with 16-bit UUIDs. */
    private fun openTerminal(vararg messages: TerminalMessage): TerminalUiState {
        val serial = GattFixtures.characteristic(BleConstants.uuid16(0x1234), BleConstants.uuid16(0x5678), CharacteristicProperty.NOTIFY).ref
        val channel = SerialChannel(serial, serial, WriteType.WITH_RESPONSE, NotificationMode.NOTIFY, isNordicUart = true)
        return TerminalUiState("AA:BB", connectionState = BleConnectionState.READY, channel = channel, isOpen = true, messages = messages.toList())
    }

    /** Shows the terminal, without decorative motion. */
    private fun showTerminal(state: TerminalUiState, actions: TerminalActions = TerminalActions()) = compose.setContent {
        BleExplorerTheme(reduceMotion = true) { TerminalContent(state, onBack = null, onMessageShown = {}, actions = actions) }
    }
}
