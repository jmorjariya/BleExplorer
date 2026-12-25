package com.example.bleexplorer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Devices scroll under the title bar, but nothing starts out hidden behind it. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class ScannerUnderBarTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: the list reaches the top of the screen, and its content starts below the title. */
    @Test
    fun listReachesBehindTheBar() {
        show(BluetoothAvailability.ON)

        assertEquals(0.dp, top("deviceList"))
        assertTrue(top("deviceCount") >= bottomOf("BLE Scanner"))
    }

    /** Verifies: a problem is shown below the title, and the list content starts below it. */
    @Test
    fun problemPushesTheContentDown() {
        show(BluetoothAvailability.OFF)

        assertTrue(topOf("Turn on") >= bottomOf("BLE Scanner"))
        assertTrue(top("deviceCount") >= bottomOf("Turn on"))
    }

    /** Verifies: a problem stays in place while devices scroll behind it. */
    @Test
    fun problemStaysInPlace() {
        show(BluetoothAvailability.OFF)
        val before = topOf("Turn on")

        compose.onNodeWithTag("deviceList").performTouchInput { swipeUp() }
        compose.waitForIdle()

        compose.onNodeWithText("Turn on").assertIsDisplayed()
        assertEquals(before, topOf("Turn on"))
    }

    private fun top(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top
    private fun topOf(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top
    private fun bottomOf(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().bottom

    /** The scanner with enough devices to scroll. */
    private fun show(availability: BluetoothAvailability) {
        val devices = (1..9).map { UiTestData.device("AA:BB:CC:00:00:0$it", "Sensor $it") }
        val state = ScannerUiState(devices = devices, totalDevices = devices.size, availability = availability)
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                ScannerContent(state, UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
    }
}
