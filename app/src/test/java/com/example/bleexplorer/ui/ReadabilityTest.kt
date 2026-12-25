package com.example.bleexplorer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.presentation.device.DeviceActions
import com.example.bleexplorer.presentation.device.DeviceDetailsContent
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattExplorerContent
import com.example.bleexplorer.presentation.gatt.WriteCharacteristicDialog
import com.example.bleexplorer.presentation.scanner.ScanFilterState
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.presentation.settings.SettingsActions
import com.example.bleexplorer.presentation.settings.SettingsContent
import com.example.bleexplorer.presentation.terminal.ConnectedDevice
import com.example.bleexplorer.presentation.terminal.MessageDirection
import com.example.bleexplorer.presentation.terminal.TerminalActions
import com.example.bleexplorer.presentation.terminal.TerminalContent
import com.example.bleexplorer.presentation.terminal.TerminalHomeContent
import com.example.bleexplorer.presentation.terminal.TerminalMessage
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * Screens must stay readable on the narrowest phones and at Android's largest font size: no
 * word split over two lines and no text cut off without an ellipsis.
 *
 * Uses real text metrics, and a window tall enough to show whole screens.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w420dp-h5000dp-mdpi")
class ReadabilityTest {

    @get:Rule
    val compose = createComposeRule()

    private val sensor = UiTestData.device("C4:7C:8D:6A:11:02", "Polar H10", type = AdvertisedDeviceType.HEART_RATE)

    /** Verifies: scan results stay readable, including while services are being discovered. */
    @Test
    fun scanner() = assertReadable {
        val devices = listOf(UiTestData.talkativeDevice, sensor)
        ScannerContent(
            ScannerUiState(
                devices = devices,
                totalDevices = devices.size,
                scanStatus = ScanStatus(isScanning = true, startedAtMillis = System.currentTimeMillis(), timeoutMillis = 30_000),
                connectionStates = mapOf(sensor.address to BleConnectionState.DISCOVERING_SERVICES),
            ),
            UiTestData.permissions(),
            selectedAddress = null,
            onMessageShown = {},
            ScannerActions(),
        )
    }

    /** Verifies: every card on the details screen stays readable. */
    @Test
    fun deviceDetails() = assertReadable {
        DeviceDetailsContent(UiTestData.readyDetails(), UiTestData.gatt(), DeviceActions(), GattActions())
    }

    /** Verifies: services and characteristics stay readable. */
    @Test
    fun gattExplorer() = assertReadable { GattExplorerContent(UiTestData.gatt(), GattActions()) }

    /** Verifies: 20 bytes, the most that fits the default MTU, are never shortened on a narrow phone. */
    @Test
    fun fullPacketIsListedCompletely() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                Box(Modifier.requiredWidth(320.dp)) {
                    GattExplorerContent(UiTestData.gatt(value = ByteArray(20) { it.toByte() }), GattActions())
                }
            }
        }

        val packets = textLayouts().filter { "00 01 02" in it.layoutInput.text }

        assertEquals("latest value and list of updates", 2, packets.size)
        assertTrue(packets.none { it.multiParagraph.didExceedMaxLines })
    }

    /** Verifies: settings stay readable, including the options in the choice rows. */
    @Test
    fun settings() = assertReadable { SettingsContent(AppSettings(), emptyList(), SettingsActions()) }

    /** Verifies: the terminal stays readable. */
    @Test
    fun terminal() = assertReadable {
        val message = TerminalMessage(1, MessageDirection.OUTGOING, "ping".toByteArray(), timestamp = Instant.EPOCH)
        TerminalContent(UiTestData.terminal(message), onBack = {}, onMessageShown = {}, actions = TerminalActions())
    }

    /** Verifies: the list of connected devices stays readable. */
    @Test
    fun terminalHome() = assertReadable {
        TerminalHomeContent(listOf(ConnectedDevice("E1:22:5B:90:4F:7A", "nRF52 UART", false)), onOpen = {})
    }

    /** Verifies: all quick filters and their reset are on screen without scrolling sideways. */
    @Test
    fun filtersFitOnANarrowPhone() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                Box(Modifier.requiredWidth(320.dp)) {
                    ScannerContent(
                        ScannerUiState(filter = ScanFilterState(hideUnnamed = true, nordicOnly = true)),
                        UiTestData.permissions(),
                        selectedAddress = null,
                        onMessageShown = {},
                        ScannerActions(),
                    )
                }
            }
        }
        val screen = compose.onNodeWithTag("deviceList").getUnclippedBoundsInRoot()
        val reset = compose.onNodeWithText("Reset").getUnclippedBoundsInRoot()
        assertTrue("Reset ends at ${reset.right}, the screen at ${screen.right}", reset.right <= screen.right)
    }

    /** Verifies: the input stays reachable when the keyboard leaves little room for the dialog. */
    @Test
    @Config(qualifiers = "w320dp-h300dp-mdpi")
    fun writeDialogScrollsWhenThereIsLittleRoom() {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                WriteCharacteristicDialog(UiTestData.controlPoint, mtu = 23, onDismiss = {}, onWrite = { _, _, _ -> })
            }
        }
        compose.onNodeWithTag("writeInput").performScrollTo().assertIsDisplayed()
    }

    /** Shows [screen] in each of the [windows] and expects no hard-to-read text. */
    private fun assertReadable(screen: @Composable () -> Unit) {
        var window by mutableStateOf(windows.first())
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, window.fontScale)) {
                BleExplorerTheme(reduceMotion = true) {
                    Box(Modifier.requiredWidth(window.width.dp)) { screen() }
                }
            }
        }
        val problems = windows.flatMap {
            compose.runOnIdle { window = it }
            compose.waitForIdle()
            textLayouts().flatMap(::problems).map { problem -> "$it: $problem" }
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    /** Layout of every text on screen. */
    private fun textLayouts(): List<TextLayoutResult> = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .flatMap { node ->
            buildList { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(this) }
        }

    /** What makes a text hard to read, if anything. */
    private fun problems(layout: TextLayoutResult): List<String> {
        val text = layout.layoutInput.text.text
        val cutOff = layout.multiParagraph.run { didExceedMaxLines || height > layout.size.height + 1 } &&
            layout.layoutInput.overflow != TextOverflow.Ellipsis
        // Hex values and UUIDs have no words, so they may wrap anywhere.
        val mayWrapAnywhere = layout.layoutInput.style.fontFamily == FontFamily.Monospace
        val splits = if (mayWrapAnywhere) emptyList() else (0 until layout.lineCount - 1)
            .map { layout.getLineEnd(it) }
            .filter { it in 1 until text.length && text[it - 1].isLetter() && text[it].isLetter() }
        return splits.map { "split \"${text.take(it)}|${text.drop(it)}\"" } +
            listOfNotNull("cut off \"$text\"".takeIf { cutOff })
    }

    private data class Window(val width: Int, val fontScale: Float)

    private companion object {
        val windows = listOf(Window(width = 320, fontScale = 1f), Window(width = 360, fontScale = 2f))
    }
}
