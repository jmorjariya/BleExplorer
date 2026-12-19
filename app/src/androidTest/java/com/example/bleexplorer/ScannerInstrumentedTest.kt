package com.example.bleexplorer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.BleAdvertisement
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.presentation.permissions.BlePermissionController
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device UI test of the scanner list with injected state. Runs on any emulator or phone
 * (no Bluetooth peripheral needed) via `./gradlew connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class ScannerInstrumentedTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: a listed device is shown and selecting it reports its address. */
    @Test
    fun deviceSelectionReportsAddress() {
        var selected: String? = null
        val device = BleDevice("12:34:56:78:9A:BC", "nRF Blinky", -55, BleAdvertisement(), true, 0, 0)
        compose.setContent {
            BleExplorerTheme(dynamicColor = false) {
                ScannerContent(
                    state = ScannerUiState(devices = listOf(device), totalDevices = 1),
                    permissions = BlePermissionController(PermissionStatus.GRANTED, {}, {}),
                    selectedAddress = null,
                    onMessageShown = {},
                    actions = ScannerActions(onDeviceClick = { selected = it }),
                )
            }
        }
        compose.onNodeWithText("nRF Blinky").assertIsDisplayed().performClick()
        assertEquals("12:34:56:78:9A:BC", selected)
    }
}
