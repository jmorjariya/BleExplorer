package com.example.bleexplorer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.presentation.device.DeviceActions
import com.example.bleexplorer.presentation.device.DeviceDetailsContent
import com.example.bleexplorer.presentation.device.DeviceDetailsUiState
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.components.SwitchRow
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The phone vibrates at the few moments that matter, and only then. */
@RunWith(AndroidJUnit4::class)
class HapticsTest {

    @get:Rule
    val compose = createComposeRule()

    private val felt = mutableListOf<HapticFeedbackType>()

    /** Verifies: switching on and off feel different. */
    @Test
    fun switchIsFelt() {
        var checked by mutableStateOf(false)
        show { SwitchRow("Polling", checked, { checked = it }) }

        compose.onNodeWithText("Polling").performClick()
        compose.onNodeWithText("Polling").performClick()

        assertEquals(listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff), felt)
    }

    /** Verifies: a new choice is felt, but tapping the current one again is not. */
    @Test
    fun onlyANewChoiceIsFelt() {
        var selected by mutableStateOf("Light")
        show { ChoiceRow(listOf("Light", "Dark"), selected, { it }) { selected = it } }

        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("Dark").performClick()

        assertEquals(listOf(HapticFeedbackType.SegmentTick), felt)
    }

    /** Verifies: the outcome of connecting is felt, but not the steps on the way. */
    @Test
    fun connectionOutcomeIsFelt() {
        var state by mutableStateOf(BleConnectionState.CONNECTING)
        show { Details(state) }

        compose.runOnIdle { state = BleConnectionState.DISCOVERING_SERVICES }
        compose.runOnIdle { state = BleConnectionState.READY }
        compose.runOnIdle { state = BleConnectionState.ERROR }
        compose.waitForIdle()

        assertEquals(listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Reject), felt)
    }

    /** Verifies: opening a device that is already connected is not felt. */
    @Test
    fun openingAConnectedDeviceIsNotFelt() {
        show { Details(BleConnectionState.READY) }
        compose.waitForIdle()

        assertEquals(emptyList<HapticFeedbackType>(), felt)
    }

    /** Device details in the given state. */
    @Composable
    private fun Details(state: BleConnectionState) {
        val address = "AA:BB:CC:00:00:01"
        DeviceDetailsContent(
            DeviceDetailsUiState(address, connection = DeviceConnection(address, state)),
            GattUiState(connectionState = state),
            DeviceActions(),
            GattActions(),
        )
    }

    /** Shows [content] and records its haptic feedback in [felt]. */
    private fun show(content: @Composable () -> Unit) {
        val recorder = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                felt += hapticFeedbackType
            }
        }
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalHapticFeedback provides recorder, content)
            }
        }
    }
}
