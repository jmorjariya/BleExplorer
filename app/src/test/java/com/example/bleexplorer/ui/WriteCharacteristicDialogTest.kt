package com.example.bleexplorer.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.gatt.WriteCharacteristicDialog
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Composing a characteristic write: formats, write types and validation. */
@RunWith(AndroidJUnit4::class)
class WriteCharacteristicDialogTest {

    @get:Rule
    val compose = createComposeRule()

    private val written = mutableListOf<Triple<String, DataFormat, WriteType>>()

    /** Verifies: the input is submitted with the chosen format and write type. */
    @Test
    fun submitsInputWithTheChosenFormatAndWriteType() {
        openDialog()

        compose.onNodeWithText("ASCII").performClick()
        compose.onNodeWithText(WriteType.WITHOUT_RESPONSE.label).performClick()
        compose.onNodeWithTag("writeInput").performTextInput("LED ON")
        compose.onNodeWithText("Write").performClick()

        assertEquals(listOf(Triple("LED ON", DataFormat.ASCII, WriteType.WITHOUT_RESPONSE)), written)
    }

    /** Verifies: input that is not valid HEX cannot be written. */
    @Test
    fun invalidHexCannotBeWritten() {
        openDialog()
        compose.onNodeWithText("Write").assertIsNotEnabled()

        compose.onNodeWithTag("writeInput").performTextInput("0G")

        compose.onNodeWithText("Write").assertIsNotEnabled()
    }

    /** Verifies: the size limit depends on the write type, and exceeding it is explained. */
    @Test
    fun inputLongerThanTheWriteTypeAllowsIsExplained() {
        openDialog()

        compose.onNodeWithTag("writeInput").performTextInput("AA".repeat(21))
        compose.onNodeWithText("Write").assertIsEnabled()
        compose.onNodeWithText(WriteType.WITHOUT_RESPONSE.label).performClick()

        compose.onNodeWithText("Too long: 21 bytes", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Write").assertIsNotEnabled()
    }

    /** Opens the dialog, without decorative motion. */
    private fun openDialog() = compose.setContent {
        BleExplorerTheme(reduceMotion = true) {
            WriteCharacteristicDialog(
                GattFixtures.characteristic(
                    BleConstants.uuid16(0x180D),
                    BleConstants.uuid16(0x2A39),
                    CharacteristicProperty.WRITE,
                    CharacteristicProperty.WRITE_WITHOUT_RESPONSE,
                ),
                mtu = 23,
                onDismiss = {},
                onWrite = { input, format, type -> written += Triple(input, format, type) },
            )
        }
    }
}
