package com.example.bleexplorer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.presentation.device.DeviceActions
import com.example.bleexplorer.presentation.device.DeviceDetailsContent
import com.example.bleexplorer.presentation.device.DeviceDetailsUiState
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.ShimmerDeviceList
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Reduce motion" must leave the busiest screens standing completely still. Only the plain
 * spinner is exempt, because it shows that the app has not frozen; it is left out here.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h2400dp-mdpi")
class ReducedMotionScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val address = "AA:BB:CC:00:00:01"

    /** Verifies: nothing moves while scanning with a device that is connecting. */
    @Test
    fun scannerStandsStill() = assertTrue(isStill(reduceMotion = true) { Scanner() })

    /** Verifies: nothing moves on the details screen while connecting. */
    @Test
    fun detailsStandStill() = assertTrue(isStill(reduceMotion = true) { Details() })

    /** Verifies: the scanner does move by default, so the checks above can fail. */
    @Test
    fun scannerMovesByDefault() = assertFalse(isStill(reduceMotion = false) { Scanner() })

    /** Verifies: the details screen does move by default, so the checks above can fail. */
    @Test
    fun detailsMoveByDefault() = assertFalse(isStill(reduceMotion = false) { Details() })

    /** Verifies: the pulse on the link, a live subscription and a firmware update stand still too. */
    @Test
    fun connectedDeviceStandsStill() {
        assertTrue(isStill(reduceMotion = true) { ConnectedDevice() })
        compose.onNodeWithText("Live").assertIsDisplayed()
        compose.onNodeWithText("42%").assertIsDisplayed()
    }

    /** Verifies: the placeholders shown while the first devices are being found do not shimmer. */
    @Test
    fun placeholdersStandStill() = assertTrue(isStill(reduceMotion = true) { ShimmerDeviceList() })

    /** Verifies: the illustration of an empty screen does not float. */
    @Test
    fun emptyScreenStandsStill() = assertTrue(isStill(reduceMotion = true) { EmptyScreen() })

    /** Verifies: a connected device does move by default, so the check above can fail. */
    @Test
    fun connectedDeviceMovesByDefault() = assertFalse(isStill(reduceMotion = false) { ConnectedDevice() })

    /** Verifies: placeholders do move by default, so the check above can fail. */
    @Test
    fun placeholdersMoveByDefault() = assertFalse(isStill(reduceMotion = false) { ShimmerDeviceList() })

    /** Verifies: an empty screen does move at first, so the checks on it can fail. */
    @Test
    fun emptyScreenMovesAtFirst() = assertFalse(isStill(reduceMotion = false) { EmptyScreen() })

    /** Verifies: an empty screen left open stops moving, so that it does not drain the battery. */
    @Test
    fun emptyScreenComesToRest() = assertTrue(isStill(reduceMotion = false, after = ONE_MINUTE_MILLIS) { EmptyScreen() })

    /** Verifies: a longer status is complete at once, instead of being uncovered bit by bit. */
    @Test
    fun statusChangesAtOnce() {
        var state by mutableStateOf(BleConnectionState.READY)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) { Box(Modifier.fillMaxSize()) { ConnectionStatusIndicator(state) } }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

        compose.runOnIdle { state = BleConnectionState.DISCONNECTING }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(FEW_FRAMES_MILLIS)
        val changed = screenshot()
        compose.mainClock.advanceTimeBy(LATER_MILLIS)

        compose.onNodeWithText(state.label).assertExists()
        assertTrue(changed.sameAs(screenshot()))
    }

    /** The scanner during a scan. */
    @Composable
    private fun Scanner() {
        ScannerContent(
            ScannerUiState(
                devices = listOf(UiTestData.device(address, "Sensor")),
                totalDevices = 1,
                scanStatus = ScanStatus(isScanning = true),
                connectionStates = mapOf(address to BleConnectionState.CONNECTING),
            ),
            UiTestData.permissions(),
            selectedAddress = null,
            onMessageShown = {},
            ScannerActions(),
        )
    }

    /** Details of a device that is being connected. */
    @Composable
    private fun Details() {
        DeviceDetailsContent(
            DeviceDetailsUiState(address, connection = DeviceConnection(address, BleConnectionState.CONNECTING)),
            GattUiState(connectionState = BleConnectionState.DISCONNECTED),
            DeviceActions(),
            GattActions(),
        )
    }

    /** Details of a connected device during a firmware update. */
    @Composable
    private fun ConnectedDevice() {
        DeviceDetailsContent(UiTestData.readyDetails(), UiTestData.gatt(), DeviceActions(), GattActions())
    }

    /** An empty state on its own. */
    @Composable
    private fun EmptyScreen() {
        EmptyState(Icons.Filled.Radar, "No devices yet", "Tap Scan to start.")
    }

    /** Compares two moments after all one-off transitions have ended. */
    private fun isStill(
        reduceMotion: Boolean,
        after: Long = SETTLE_MILLIS,
        content: @Composable () -> Unit,
    ): Boolean {
        compose.mainClock.autoAdvance = false
        compose.setContent { BleExplorerTheme(reduceMotion = reduceMotion) { content() } }
        compose.mainClock.advanceTimeBy(after)
        val before = screenshot()
        compose.mainClock.advanceTimeBy(LATER_MILLIS)
        return before.sameAs(screenshot())
    }

    /** Picture of the whole window. */
    private fun screenshot(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()

    private companion object {
        const val SETTLE_MILLIS = 3_000L
        const val LATER_MILLIS = 450L
        const val FEW_FRAMES_MILLIS = 100L
        const val ONE_MINUTE_MILLIS = 60_000L
    }
}
