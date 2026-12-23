package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.extensions.toHexString
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.theme.MonoTextStyle

/**
 * Material 3 card summarising one discovered device.
 *
 * Shows name (or a placeholder for unnamed devices), MAC address, animated signal meter,
 * device type, advertised services, manufacturer data, connection status and a
 * connect/disconnect button. The whole card is clickable to open details.
 *
 * @param device the device to show.
 * @param connectionState current connection state of this device.
 * @param selected highlights the card when it is open in the detail pane.
 * @param onClick opens device details.
 * @param onConnect starts a connection.
 * @param onDisconnect disconnects.
 * @param modifier layout modifier (the list passes `animateItem()` here).
 */
@Composable
fun BleDeviceCard(
    device: BleDevice,
    connectionState: BleConnectionState,
    selected: Boolean,
    onClick: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = colors,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontStyle = if (device.isUnnamed) FontStyle.Italic else FontStyle.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        device.address,
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SignalStrengthIndicator(device.rssi)
            }
            DeviceTags(device)
            AdvertisementSummary(device)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConnectionStatusIndicator(connectionState, Modifier.weight(1f))
                if (connectionState.isIdle) {
                    Button(onClick = onConnect, enabled = device.isConnectable) {
                        Icon(
                            Icons.Filled.Link,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(if (device.isConnectable) "Connect" else "Not connectable")
                    }
                } else {
                    OutlinedButton(onClick = onDisconnect) {
                        Icon(
                            Icons.Filled.LinkOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Disconnect")
                    }
                }
            }
        }
    }
}

/**
 * Chips for device type, Nordic evidence and bond state.
 *
 * @param device the device.
 */
@Composable
private fun DeviceTags(device: BleDevice) {
    val type = device.advertisement.deviceType
    val bonded = device.bondState == BondState.BONDED
    if (type == AdvertisedDeviceType.UNKNOWN && !device.advertisement.isNordic && !bonded) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (type != AdvertisedDeviceType.UNKNOWN) {
            AssistChip(onClick = {}, label = { Text(type.label) })
        }
        if (device.advertisement.isNordic && type != AdvertisedDeviceType.NORDIC) {
            AssistChip(
                onClick = {},
                label = { Text("Nordic") },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Memory,
                        null,
                        Modifier.size(AssistChipDefaults.IconSize)
                    )
                },
            )
        }
        if (bonded) AssistChip(onClick = {}, label = { Text("Bonded") })
    }
}

/**
 * One-line summaries of advertised services and manufacturer data.
 *
 * @param device the device.
 */
@Composable
private fun AdvertisementSummary(device: BleDevice) {
    val adv = device.advertisement
    if (adv.serviceUuids.isNotEmpty()) {
        val names = adv.serviceUuids.joinToString {
            UuidNameResolver.serviceName(it) ?: BleConstants.format(it)
        }
        Text(
            "Services: $names",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    adv.manufacturerData.entries.firstOrNull()?.let { (company, data) ->
        val name = UuidNameResolver.companyName(company) ?: "0x%04X".format(company)
        Text(
            "Manufacturer $name: ${data.toHexString()}",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
