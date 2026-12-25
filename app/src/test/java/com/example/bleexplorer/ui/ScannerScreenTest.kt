package com.example.bleexplorer.ui

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Scanner screen rendering and interactions (Robolectric, no Bluetooth needed). */
@RunWith(AndroidJUnit4::class)
class ScannerScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val devices = listOf(
        UiTestData.device("AA:BB:CC:00:00:01", "Thermometer"),
        UiTestData.device("AA:BB:CC:00:00:02", null),
    )

    /** Verifies: shows devices with name address and unknown placeholder. */
    @Test
    fun showsDevicesWithNameAddressAndUnknownPlaceholder() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(ScannerUiState(devices = devices, totalDevices = 2), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("Thermometer").assertIsDisplayed()
        compose.onNodeWithText("AA:BB:CC:00:00:01").assertIsDisplayed()
        compose.onNodeWithText("Unknown device").assertIsDisplayed()
        compose.onNodeWithText("2 devices").assertIsDisplayed()
    }

    /** Verifies: selecting and connecting raise callbacks. */
    @Test
    fun selectingAndConnectingRaiseCallbacks() {
        var clicked: String? = null
        var connected: String? = null
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(
                    ScannerUiState(devices = devices.take(1), totalDevices = 1),
                    UiTestData.permissions(),
                    null,
                    {},
                    ScannerActions(onDeviceClick = { clicked = it }, onConnect = { connected = it }),
                )
            }
        }
        compose.onNodeWithText("Thermometer").performClick()
        compose.onNodeWithText("Connect").performClick()
        assertEquals("AA:BB:CC:00:00:01", clicked)
        assertEquals("AA:BB:CC:00:00:01", connected)
    }

    /** Verifies: connection state is shown on the card. */
    @Test
    fun connectionStateIsShownOnTheCard() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(
                    ScannerUiState(devices = devices.take(1), totalDevices = 1, connectionStates = mapOf("AA:BB:CC:00:00:01" to BleConnectionState.READY)),
                    UiTestData.permissions(),
                    null,
                    {},
                    ScannerActions(),
                )
            }
        }
        compose.onNodeWithText("Ready").assertIsDisplayed()
        compose.onNodeWithText("Disconnect").assertIsDisplayed()
    }

    /** Verifies: empty state and scan button. */
    @Test
    fun emptyStateAndScanButton() {
        var toggled = false
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(ScannerUiState(), UiTestData.permissions(), null, {}, ScannerActions(onToggleScan = { toggled = true }))
            }
        }
        compose.onNodeWithText("No devices yet").assertIsDisplayed()
        compose.onNodeWithTag("scanButton").performClick()
        assertTrue(toggled)
    }

    /** Verifies: scanning status is shown. */
    @Test
    fun scanningStatusIsShown() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(scanStatus = ScanStatus(isScanning = true, startedAtMillis = System.currentTimeMillis())), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithTag("shimmerList").assertIsDisplayed()
        compose.onNodeWithContentDescription("Stop scan").assertIsDisplayed()
    }

    /** Verifies: permission required state requests permission. */
    @Test
    fun permissionRequiredStateRequestsPermission() {
        var requested = false
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(ScannerUiState(), UiTestData.permissions(PermissionStatus.NOT_REQUESTED) { requested = true }, null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("Grant permission").performClick()
        assertTrue(requested)
    }

    /** Verifies: permanently denied offers settings. */
    @Test
    fun permanentlyDeniedOffersSettings() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(ScannerUiState(), UiTestData.permissions(PermissionStatus.PERMANENTLY_DENIED), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("Open settings").assertIsDisplayed()
    }

    /** Verifies: tapping a device tag opens the device instead of doing nothing. */
    @Test
    fun tappingATagOpensTheDevice() {
        var clicked: String? = null
        val sensor = UiTestData.device("AA:BB:CC:00:00:03", "Pulse", type = AdvertisedDeviceType.HEART_RATE)
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(ScannerUiState(devices = listOf(sensor), totalDevices = 1), UiTestData.permissions(), null, {}, ScannerActions(onDeviceClick = { clicked = it }))
            }
        }
        compose.onNodeWithText("Heart rate sensor").performClick()
        assertEquals("AA:BB:CC:00:00:03", clicked)
    }

    /** Verifies: every filter can be reached on a small screen. */
    @Test
    fun allFiltersAreReachableOnASmallScreen() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(devices = devices, totalDevices = 2), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithText("Service UUID (e.g. 180D)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("RSSI -100 to 0 dBm").performScrollTo().assertIsDisplayed()
    }

    /** Verifies: the header says how many devices the filters hide. */
    @Test
    fun headerCountsHiddenDevices() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(devices = devices.take(1), totalDevices = 2), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("1 of 2 devices shown").assertIsDisplayed()
    }

    /** Verifies: a failed scan says why instead of only stopping. */
    @Test
    fun failedScanExplainsWhy() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(scanStatus = ScanStatus(errorMessage = "Scanning too frequently")), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("Scan stopped").assertIsDisplayed()
        compose.onNodeWithText("Scanning too frequently").assertIsDisplayed()
    }

    /** Verifies: a message is only acknowledged after it has been on screen for a while. */
    @Test
    fun messageIsShownAndThenAcknowledged() {
        var acknowledged = 0
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(message = "Connection lost"), UiTestData.permissions(), null, { acknowledged++ }, ScannerActions())
            }
        }
        compose.onNodeWithText("Connection lost").assertIsDisplayed()
        assertEquals(0, acknowledged)

        compose.mainClock.advanceTimeBy(10_000)

        assertEquals(1, acknowledged)
    }

    /** Verifies: every filter can be set up before the first device is found. */
    @Test
    fun allFiltersAreAvailableBeforeTheFirstDevice() {
        compose.setContent {
            BleExplorerTheme(dynamicColor = false, reduceMotion = true) {
                ScannerContent(ScannerUiState(), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithText("Nordic only").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hide unnamed").performScrollTo().assertIsDisplayed()
    }

    /**
     * Verifies: one node per card announces the connection and nothing else on it. The node has to
     * exist before the change, because screen readers stay silent about nodes that just appeared.
     */
    @Test
    fun connectionChangesAreAnnouncedByANodeThatIsAlwaysThere() {
        var state by mutableStateOf(ScannerUiState(devices = devices.take(1), totalDevices = 1))
        show { state }
        fun announcers() = compose.accessibilityNodes()
            .filterValues { it.liveRegion != View.ACCESSIBILITY_LIVE_REGION_NONE }
        val before = announcers()

        state = state.copy(connectionStates = mapOf(devices.first().address to BleConnectionState.CONNECTING))

        val after = announcers()
        assertEquals(before.keys, after.keys)
        assertEquals(listOf("Connection: Connecting…"), after.values.map { it.contentDescription })
    }

    /** Verifies: screen readers can tell which device is open in the pane next to the list. */
    @Test
    fun openDeviceIsMarkedAsSelected() {
        show(selected = devices.first().address) { ScannerUiState(devices = devices, totalDevices = devices.size) }

        compose.onNode(hasText(devices.first().address) and hasClickAction()).assertIsSelected()
    }

    /** Verifies: coming back with open filters does not throw the user back to the top. */
    @Test
    fun returningWithOpenFiltersKeepsThePosition() {
        val many = (10..40).map { UiTestData.device("AA:BB:CC:00:00:$it", "Sensor $it") }
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            BleExplorerTheme(reduceMotion = true) {
                ScannerContent(ScannerUiState(devices = many, totalDevices = many.size), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithTag("deviceList").performScrollToIndex(20)
        compose.onNodeWithTag("deviceCount").assertDoesNotExist()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("deviceCount").assertDoesNotExist()
    }

    /** Verifies: opening the filters brings them into view when the list is scrolled down. */
    @Test
    fun openingFiltersScrollsToThem() {
        val many = (10..40).map { UiTestData.device("AA:BB:CC:00:00:$it", "Sensor $it") }
        show { ScannerUiState(devices = many, totalDevices = many.size) }
        compose.onNodeWithTag("deviceList").performScrollToIndex(20)

        compose.onNodeWithContentDescription("Filters").performClick()

        compose.onNodeWithTag("deviceCount").assertIsDisplayed()
    }

    /** Verifies: a scan started while the last one is still fading out has its own clock. */
    @Test
    fun quickRestartHasAFreshClock() {
        val now = System.currentTimeMillis()
        val first = ScanStatus(isScanning = true, startedAtMillis = now - 25_000, timeoutMillis = 30_000)
        var status by mutableStateOf(first)
        compose.mainClock.autoAdvance = false
        show(reduceMotion = false) { ScannerUiState(scanStatus = status) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { status = first.copy(isScanning = false) }
        compose.waitForIdle()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("25s of 30s").assertExists()

        compose.runOnIdle { status = first.copy(startedAtMillis = now) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithText("25s of 30s").assertDoesNotExist()
    }

    /** Verifies: the header does not claim to be ready while Bluetooth is off. */
    @Test
    fun headerIsNotReadyWhileBluetoothIsOff() {
        show { ScannerUiState(availability = BluetoothAvailability.OFF) }

        compose.onNodeWithText("Ready to scan").assertDoesNotExist()
        compose.onNodeWithText("Not scanning").assertIsDisplayed()
    }

    /** Verifies: TalkBack hears the connection once, although the card also shows it as text. */
    @Test
    fun connectionIsSpokenOnce() {
        val device = devices.first()
        show {
            ScannerUiState(
                devices = listOf(device),
                totalDevices = 1,
                connectionStates = mapOf(device.address to BleConnectionState.READY),
            )
        }

        assertEquals(listOf("Connection: Ready"), compose.spokenTexts().filter { it.endsWith("Ready") })
    }

    /** Verifies: a beacon says that it takes no connections, and nothing about a connection. */
    @Test
    fun deviceWithoutConnectionsHasNoConnectionStatus() {
        show { ScannerUiState(devices = listOf(devices.first().copy(isConnectable = false)), totalDevices = 1) }

        val spoken = compose.spokenTexts()

        assertTrue("Not connectable" in spoken)
        assertEquals(emptyList<String>(), spoken.filter { it.startsWith("Connection:") })
    }

    /** Verifies: a failed connection is spoken even if the device has stopped taking connections. */
    @Test
    fun failedConnectionIsSpokenWithoutAButton() {
        val device = devices.first().copy(isConnectable = false)
        show {
            ScannerUiState(
                devices = listOf(device),
                totalDevices = 1,
                connectionStates = mapOf(device.address to BleConnectionState.ERROR),
            )
        }

        val spoken = compose.spokenTexts()

        assertTrue("$spoken", "Connection: Error" in spoken && "Not connectable" in spoken)
    }

    /** Verifies: the radar does not repeat in other words what the headline next to it says. */
    @Test
    fun scanStateIsSpokenOnce() {
        show { ScannerUiState(scanStatus = ScanStatus(isScanning = true, startedAtMillis = 0)) }

        assertEquals(listOf("Scanning…"), compose.spokenTexts().filter { it.startsWith("Scanning") })
    }

    /** Verifies: a scan that ended by itself says why. */
    @Test
    fun finishedScanNamesItsTimeLimit() {
        show { ScannerUiState(scanStatus = ScanStatus(timeoutMillis = 30_000, stoppedByTimeout = true)) }

        compose.onNodeWithText("Scan finished").assertIsDisplayed()
        compose.onNodeWithText("Time limit of 30s reached").assertIsDisplayed()
    }

    /** Shows the scanner, without decorative motion unless asked for. */
    private fun show(
        selected: String? = null,
        reduceMotion: Boolean = true,
        state: () -> ScannerUiState,
    ) = compose.setContent {
        BleExplorerTheme(reduceMotion = reduceMotion) {
            ScannerContent(state(), UiTestData.permissions(), selected, {}, ScannerActions())
        }
    }
}
