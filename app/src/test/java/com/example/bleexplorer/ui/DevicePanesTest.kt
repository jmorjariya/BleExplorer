package com.example.bleexplorer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.presentation.device.DeviceActions
import com.example.bleexplorer.presentation.device.DeviceDetailsContent
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.navigation.DevicePanes
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Going from the device list to a connected device. */
@RunWith(AndroidJUnit4::class)
class DevicePanesTest {

    @get:Rule
    val compose = createComposeRule()

    /** Input mode of the test's choice, because Robolectric is never in touch mode. */
    private class FixedInputMode(override val inputMode: InputMode) : InputModeManager {
        override fun requestInputMode(inputMode: InputMode) = inputMode == this.inputMode
    }

    /** Shows a list with two devices, both connected. */
    private fun show(inputMode: InputMode) = compose.setContent {
        CompositionLocalProvider(LocalInputModeManager provides FixedInputMode(inputMode)) {
            BleExplorerTheme(reduceMotion = true) {
                DevicePanes(
                    list = { _, onOpen ->
                        Column {
                            TextButton(onClick = { onOpen(FIRST) }) { Text("Open first") }
                            TextButton(onClick = { onOpen(SECOND) }) { Text("Open second") }
                        }
                    },
                    details = { address, showBack, onBack ->
                        val state = UiTestData.readyDetails().copy(address = address)
                        Column {
                            if (showBack) TextButton(onBack) { Text("Back to the list") }
                            DeviceDetailsContent(state, UiTestData.gatt(), DeviceActions(), GattActions())
                        }
                    },
                )
            }
        }
    }

    /** Opens a device and expects its top, with no text field asking for the keyboard. */
    private fun assertOpensAtTheTop(inputMode: InputMode) {
        show(inputMode)

        compose.onNodeWithText("Open first").performClick()

        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        compose.onNodeWithText("Disconnect").assertIsDisplayed()
    }

    /** Verifies: a tap on a device neither scrolls to a text field nor brings up the keyboard. */
    @Test
    @Config(qualifiers = PHONE)
    fun tappedDeviceOpensAtTheTop() = assertOpensAtTheTop(InputMode.Touch)

    /** Verifies: the same goes for a device opened with a hardware keyboard. */
    @Test
    @Config(qualifiers = PHONE)
    fun deviceOpenedWithKeysOpensAtTheTop() = assertOpensAtTheTop(InputMode.Keyboard)

    /** Verifies: a phone shows the list or a device, with a way back to the list. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneShowsOnePaneAtATime() {
        show(InputMode.Touch)

        compose.onNodeWithText("Open first").performClick()
        compose.onNodeWithText("Open second").assertDoesNotExist()
        compose.onNodeWithText("Back to the list").performClick()

        compose.onNodeWithText("Open second").assertIsDisplayed()
        compose.onNodeWithText("Disconnect").assertDoesNotExist()
    }

    /** Verifies: a tablet shows the list and a device side by side, so there is no need for a way back. */
    @Test
    @Config(qualifiers = TABLET)
    fun tabletShowsBothPanes() {
        show(InputMode.Touch)

        compose.onNodeWithText("Open first").performClick()

        compose.onNodeWithText("Open second").assertIsDisplayed()
        compose.onNodeWithText("Disconnect").assertIsDisplayed()
        compose.onNodeWithText("Back to the list").assertDoesNotExist()
    }

    /** Verifies: next to the list, another device starts at its top and not where the last one was left. */
    @Test
    @Config(qualifiers = TABLET)
    fun anotherDeviceStartsAtTheTop() {
        show(InputMode.Touch)
        compose.onNodeWithText("Open first").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("GATT services (1)"))
        compose.onNodeWithText("Disconnect").assertIsNotDisplayed()

        compose.onNodeWithText("Open second").performClick()

        compose.onNodeWithText("Disconnect").assertIsDisplayed()
    }

    private companion object {
        const val FIRST = "E1:22:5B:90:4F:7A"
        const val SECOND = "D4:12:AB:00:00:02"
        const val PHONE = "w411dp-h914dp"
        const val TABLET = "w1280dp-h800dp"
    }
}
