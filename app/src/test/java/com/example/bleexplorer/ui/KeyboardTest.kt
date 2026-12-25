package com.example.bleexplorer.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.presentation.navigation.AppShell
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.presentation.terminal.MessageDirection
import com.example.bleexplorer.presentation.terminal.TerminalActions
import com.example.bleexplorer.presentation.terminal.TerminalContent
import com.example.bleexplorer.presentation.terminal.TerminalMessage
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Screens must end exactly where the keyboard begins, with the app's real navigation bar (on
 * phones) or rail (on wide screens) around them.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h700dp-mdpi")
class KeyboardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Verifies: on phones the terminal's input sits on the keyboard, although the bar is below it. */
    @Test
    fun terminalEndsAtTheKeyboardOnPhones() {
        show { Terminal() }

        dispatchInsets(KEYBOARD)

        assertEquals(INPUT_PADDING.toFloat(), gapToKeyboard("terminalInput"), 1f)
    }

    /** Verifies: the same next to a rail, where only the system's own bar is below the screen. */
    @Test
    @Config(qualifiers = "w900dp-h700dp-mdpi")
    fun terminalEndsAtTheKeyboardOnWideScreens() {
        show { Terminal() }

        dispatchInsets(KEYBOARD)

        assertEquals(INPUT_PADDING.toFloat(), gapToKeyboard("terminalInput"), 1f)
    }

    /**
     * Verifies: in landscape, where a keyboard leaves very little room, everything else makes way
     * for the input, which keeps its focus, because the keyboard would close without it.
     */
    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun terminalInputIsCompleteInLandscape() {
        show { Terminal() }
        compose.onNodeWithTag("terminalInput").performTextInput("ping")

        dispatchInsets(LANDSCAPE_KEYBOARD)

        val input = compose.onNodeWithTag("terminalInput").assertIsFocused().assert(hasText("ping"))
        val height = input.getUnclippedBoundsInRoot().height
        assertTrue("input is $height high", height >= OutlinedTextFieldDefaults.MinHeight)
        assertEquals(INPUT_PADDING.toFloat(), gapToKeyboard("terminalInput", LANDSCAPE_KEYBOARD), 1f)
    }

    /** Verifies: title, status and formats are back as soon as the keyboard is closed. */
    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun everythingIsBackAfterTypingInLandscape() {
        show { Terminal() }
        dispatchInsets(LANDSCAPE_KEYBOARD)
        listOf("nRF52 UART", "Ready", "HEX").forEach { compose.onNodeWithText(it).assertDoesNotExist() }

        dispatchInsets(keyboard = 0)

        listOf("nRF52 UART", "Ready", "HEX").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    /** Verifies: in portrait there is enough room to keep everything on screen while typing. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun everythingStaysWhileTypingInPortrait() {
        show { Terminal() }

        dispatchInsets(KEYBOARD)

        listOf("nRF52 UART", "Ready", "HEX").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    /** Verifies: opening the keyboard to answer does not push the newest messages out of view. */
    @Test
    fun newestMessageStaysInView() {
        val lines = (1L..40L).map {
            TerminalMessage(it, MessageDirection.INCOMING, "line $it".toByteArray(), timestamp = Instant.EPOCH)
        }
        show { Terminal(messages = lines) }
        compose.onNodeWithText("line 40").assertIsDisplayed()

        dispatchInsets(KEYBOARD)

        compose.onNodeWithText("line 40").assertIsDisplayed()
    }

    /** Verifies: the list with the filter fields ends at the keyboard, so all can be reached. */
    @Test
    fun scannerListEndsAtTheKeyboard() {
        show { ScannerContent(ScannerUiState(), UiTestData.permissions(), null, onMessageShown = {}, ScannerActions()) }

        dispatchInsets(KEYBOARD)

        assertEquals(0f, gapToKeyboard("deviceList"), 1f)
    }

    /** Verifies: messages, such as an error about what was typed, are not hidden by the keyboard. */
    @Test
    fun messagesAreShownAboveTheKeyboard() {
        show { Terminal(message = "Invalid hex") }

        dispatchInsets(KEYBOARD)

        val message = compose.onNodeWithText("Invalid hex").getUnclippedBoundsInRoot()
        assertTrue("message ends at ${message.bottom}", message.bottom <= windowBottom() - KEYBOARD.dp)
    }

    /** Verifies: a screen that slides in while the keyboard is open has its final size all along. */
    @Test
    fun slidingScreenKeepsItsSize() {
        var visible by mutableStateOf(true)
        show {
            AnimatedVisibility(visible, enter = slideInHorizontally(tween(SLIDE_MILLIS)) { it / 6 }) { Terminal() }
        }
        dispatchInsets(KEYBOARD)
        val settled = sizeOf("terminalInput")
        compose.runOnIdle { visible = false }
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.runOnIdle { visible = true }
        compose.waitForIdle()
        val sizes = List(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            sizeOf("terminalInput")
        }

        assertEquals(setOf(settled), sizes.toSet())
    }

    /** An open terminal, optionally with a [message] for the user. */
    @Composable
    private fun Terminal(message: String? = null, messages: List<TerminalMessage> = emptyList()) {
        TerminalContent(
            UiTestData.terminal(*messages.toTypedArray()).copy(message = message),
            onBack = {},
            onMessageShown = {},
            TerminalActions(),
        )
    }

    /** Shows a screen inside the app's shell, with the keyboard closed. */
    private fun show(screen: @Composable () -> Unit) {
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                AppShell(isSelected = { it.label == "Terminal" }, onSelect = {}, content = screen)
            }
        }
        dispatchInsets(keyboard = 0)
    }

    /** Opens the keyboard to the given height, or closes it with 0. */
    private fun dispatchInsets(keyboard: Int) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, SYSTEM_BAR))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0)
            .build()
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        compose.waitForIdle()
    }

    /** Distance in dp from the bottom of a node to the top of the keyboard. */
    private fun gapToKeyboard(tag: String, keyboard: Int = KEYBOARD): Float {
        val bottom = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().bottom
        return (windowBottom() - keyboard.dp - bottom).value
    }

    /** Size of a node in pixels. */
    private fun sizeOf(tag: String): IntSize = compose.onNodeWithTag(tag).fetchSemanticsNode().size

    /** Bottom edge of the window. */
    private fun windowBottom(): Dp = compose.onRoot().getUnclippedBoundsInRoot().bottom

    private companion object {
        const val KEYBOARD = 300
        const val LANDSCAPE_KEYBOARD = 200
        const val STATUS_BAR = 24
        const val SYSTEM_BAR = 48

        /** Space between the terminal's text field and the end of the screen. */
        const val INPUT_PADDING = 8
        const val SLIDE_MILLIS = 200

        /** Enough to cover the whole slide and a little more. */
        const val FRAMES = 16
    }
}
