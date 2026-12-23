package com.example.bleexplorer.presentation.gatt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.example.bleexplorer.ui.theme.MonoTextStyle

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
@OptIn(ExperimentalMaterial3Api::class)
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
    val encoded = if (input.isEmpty()) null else PayloadCodec.encode(input, format)
    val size = encoded?.getOrNull()?.size ?: 0
    val max = PayloadLimits.maxWriteLength(mtu, writeType)
    val error = when {
        encoded == null -> null
        encoded.isFailure -> encoded.exceptionOrNull()?.message
        size > max -> "Too long: $size bytes, ${writeType.label.lowercase()} allows $max at MTU $mtu"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Write to ${
                    UuidNameResolver.characteristicName(characteristic.uuid) ?: BleConstants.format(
                        characteristic.uuid
                    )
                }"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FormatSelector(format) { format = it }
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        8.dp
                    )
                ) {
                    characteristic.supportedWriteTypes.forEach { type ->
                        FilterChip(
                            selected = writeType == type,
                            onClick = { writeType = type },
                            label = { Text(type.label) })
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(if (format == DataFormat.HEX) "Hex bytes, e.g. 01 A0 FF" else "Text") },
                    textStyle = MonoTextStyle,
                    isError = error != null,
                    supportingText = {
                        Text(
                            error ?: "$size / $max bytes",
                            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("writeInput"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onWrite(input, format, writeType) },
                enabled = encoded?.isSuccess == true && error == null
            ) { Text("Write") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
