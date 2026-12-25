package com.example.bleexplorer.presentation.gatt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.theme.MonoTextStyle

/**
 * Write dialog for the characteristic the user picked, if any.
 *
 * @param target characteristic to write to, or `null` to show nothing.
 * @param mtu negotiated MTU.
 * @param viewModel performs the write.
 * @param onClose called when the dialog is done, whether or not something was written.
 */
@Composable
fun WriteDialogHost(
    target: BleCharacteristic?,
    mtu: Int,
    viewModel: GattExplorerViewModel,
    onClose: () -> Unit,
) {
    if (target == null) return
    WriteCharacteristicDialog(target, mtu, onDismiss = onClose) { input, format, type ->
        viewModel.onWrite(target.ref, input, format, type)
        onClose()
    }
}

/**
 * Dialog to compose a characteristic write.
 *
 * Validation happens as the user types: HEX syntax, ASCII range and the size limit for the
 * selected write type at the current MTU. The Write button stays disabled while the input is
 * invalid, so nothing is ever truncated or silently "fixed".
 *
 * @param characteristic target characteristic (offered write types come from its properties).
 * @param mtu negotiated MTU.
 * @param onDismiss closes the dialog.
 * @param onWrite submits the input, format and write type.
 */
@Composable
fun WriteCharacteristicDialog(
    characteristic: BleCharacteristic,
    mtu: Int,
    onDismiss: () -> Unit,
    onWrite: (String, DataFormat, WriteType) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf(DataFormat.HEX) }
    var writeType by rememberSaveable { mutableStateOf(characteristic.supportedWriteTypes.first()) }
    val payload = checkPayload(input, format, writeType, mtu)
    val name = UuidNameResolver.characteristicName(characteristic.uuid)
        ?: BleConstants.format(characteristic.uuid)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write to $name") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChoiceRow(DataFormat.entries, format, { it.label }) { format = it }
                WriteTypeChips(characteristic.supportedWriteTypes, writeType) { writeType = it }
                PayloadField(input, format, payload) { input = it }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onWrite(input, format, writeType) },
                enabled = input.isNotEmpty() && payload.error == null,
            ) { Text("Write") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Result of validating the typed payload.
 *
 * @property size encoded length in bytes, 0 while the input is invalid.
 * @property max most bytes the write type can send.
 * @property error why the payload cannot be written, or `null`.
 */
private class PayloadCheck(val size: Int, val max: Int, val error: String?)

/**
 * Validates the input against its format and the limit of the write type.
 *
 * @param input typed text.
 * @param format how to encode it.
 * @param type write type.
 * @param mtu negotiated MTU.
 * @return the result; empty input is not an error.
 */
private fun checkPayload(input: String, format: DataFormat, type: WriteType, mtu: Int): PayloadCheck {
    val max = PayloadLimits.maxWriteLength(mtu, type)
    if (input.isEmpty()) return PayloadCheck(0, max, error = null)
    val bytes = PayloadCodec.encode(input, format).getOrElse {
        return PayloadCheck(0, max, it.message ?: "Invalid ${format.label} input")
    }
    val tooLong = "Too long: ${bytes.size} bytes, ${type.label.lowercase()} allows $max at MTU $mtu"
    return PayloadCheck(bytes.size, max, tooLong.takeIf { bytes.size > max })
}

/**
 * One chip per write type. They wrap, because two do not fit side by side in a dialog on a phone.
 *
 * @param types write types the characteristic supports.
 * @param selected current write type.
 * @param onSelect called with the new write type.
 */
@Composable
private fun WriteTypeChips(
    types: Collection<WriteType>,
    selected: WriteType,
    onSelect: (WriteType) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        types.forEach { type ->
            FilterChip(selected == type, onClick = { onSelect(type) }, label = { Text(type.label) })
        }
    }
}

/**
 * Input field that shows the payload size, or what is wrong with it.
 *
 * @param input typed text.
 * @param format picks the hint.
 * @param payload validation result.
 * @param onChange called with the new text.
 */
@Composable
private fun PayloadField(
    input: String,
    format: DataFormat,
    payload: PayloadCheck,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = input,
        onValueChange = onChange,
        label = { Text(if (format == DataFormat.HEX) "Hex bytes, e.g. 01 A0 FF" else "Text") },
        textStyle = MonoTextStyle,
        isError = payload.error != null,
        supportingText = { Text(payload.error ?: "${payload.size} / ${payload.max} bytes") },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("writeInput"),
    )
}
