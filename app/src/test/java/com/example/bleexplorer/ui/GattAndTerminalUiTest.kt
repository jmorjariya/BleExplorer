package com.example.bleexplorer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattExplorerContent
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.presentation.gatt.key
import com.example.bleexplorer.presentation.terminal.MessageDirection
import com.example.bleexplorer.presentation.terminal.TerminalActions
import com.example.bleexplorer.presentation.terminal.TerminalContent
import com.example.bleexplorer.presentation.terminal.TerminalMessage
import com.example.bleexplorer.presentation.terminal.TerminalUiState
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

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
}
