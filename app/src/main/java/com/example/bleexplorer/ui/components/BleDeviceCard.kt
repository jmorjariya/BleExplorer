package com.example.bleexplorer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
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
import com.example.bleexplorer.ui.theme.revealEnter
import com.example.bleexplorer.ui.theme.revealExit

/**
 * Card summarising one discovered device.
 *
 * Shows a type icon with a connection ring, name (or a placeholder for unnamed devices), MAC
 * address, signal, tags, advertised services and a connect/disconnect button, which moves below
 * the tags where they do not fit side by side. The whole card is clickable to open details.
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
    AppCard(
        modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        onClick = onClick,
        selected = selected,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DeviceAvatar(device.advertisement.deviceType, connectionState)
                DeviceTitle(device, Modifier.weight(1f))
                SignalStrengthIndicator(device.rssi)
            }
            ConnectionControls(device, connectionState, onConnect, onDisconnect)
            AdvertisementSummary(device)
        }
    }
}

/**
 * Tags and connection status with the button next to them, or below where that does not fit.
 * Devices that do not accept connections have a note instead of the button.
 *
 * @param device the device.
 * @param state current connection state.
 * @param onConnect starts a connection.
 * @param onDisconnect disconnects.
 */
@Composable
private fun ConnectionControls(
    device: BleDevice,
    state: BleConnectionState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val hasButton = device.isConnectable || !state.isIdle
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DeviceTags(device)
            AnimatedVisibility(
                visible = state != BleConnectionState.DISCONNECTED,
                enter = revealEnter(),
                exit = revealExit(),
            ) {
                // Comes and goes, so the container of the button speaks for it where there is one.
                ConnectionStatusIndicator(
                    state,
                    if (hasButton) Modifier.semantics { hideFromAccessibility() } else Modifier,
                )
            }
        }
        if (hasButton) {
            Box(Modifier.announceConnection(state)) {
                ConnectButton(state, onConnect, onDisconnect)
            }
        } else {
            Text(
                "Not connectable",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Device name over its address.
 *
 * @param device the device.
 * @param modifier layout modifier.
 */
@Composable
private fun DeviceTitle(device: BleDevice, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = device.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontStyle = if (device.isUnnamed) FontStyle.Italic else FontStyle.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            device.address,
            style = MonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Connect or disconnect, depending on the state.
 *
 * @param state current connection state.
 * @param onConnect starts a connection.
 * @param onDisconnect disconnects.
 */
@Composable
private fun ConnectButton(
    state: BleConnectionState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    if (state.isIdle) {
        FilledTonalButton(onClick = onConnect) { ButtonLabel(Icons.Filled.Link, "Connect") }
    } else {
        OutlinedButton(onClick = onDisconnect) { ButtonLabel(Icons.Filled.LinkOff, "Disconnect") }
    }
}

/**
 * Icon and text with the standard Material spacing, for use inside buttons.
 *
 * @param icon leading icon.
 * @param text label.
 */
@Composable
fun ButtonLabel(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(text, maxLines = 1)
}

/**
 * Tags for device type, Nordic evidence and bond state.
 *
 * @param device the device.
 */
@Composable
private fun DeviceTags(device: BleDevice) {
    val type = device.advertisement.deviceType
    val bonded = device.bondState == BondState.BONDED
    if (type == AdvertisedDeviceType.UNKNOWN && !device.advertisement.isNordic && !bonded) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (type != AdvertisedDeviceType.UNKNOWN) Tag(type.label)
        if (device.advertisement.isNordic && type != AdvertisedDeviceType.NORDIC) {
            Tag("Nordic", icon = Icons.Filled.Memory, tone = TagTone.TERTIARY)
        }
        if (bonded) Tag("Bonded", icon = Icons.Filled.Verified, tone = TagTone.PRIMARY)
    }
}

/**
 * Short summaries of advertised services and manufacturer data.
 *
 * @param device the device.
 */
@Composable
private fun AdvertisementSummary(device: BleDevice) {
    val adv = device.advertisement
    val maker = adv.manufacturerData.entries.firstOrNull()
    if (adv.serviceUuids.isEmpty() && maker == null) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (adv.serviceUuids.isNotEmpty()) {
            val names = adv.serviceUuids.joinToString {
                UuidNameResolver.serviceName(it) ?: BleConstants.format(it)
            }
            SummaryLine("Services: $names", maxLines = 2)
        }
        maker?.let { (company, data) ->
            val name = UuidNameResolver.companyName(company) ?: "0x%04X".format(company)
            SummaryLine("Manufacturer $name: ${data.toHexString()}", maxLines = 1)
        }
    }
}

/** Secondary text that ends in an ellipsis where it is too long. */
@Composable
private fun SummaryLine(text: String, maxLines: Int) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)
