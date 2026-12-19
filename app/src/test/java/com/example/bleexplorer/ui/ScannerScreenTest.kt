package com.example.bleexplorer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.permissions.PermissionStatus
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
        compose.onNodeWithText("Looking for devices…").assertIsDisplayed()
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
}
