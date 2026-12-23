package com.example.bleexplorer.presentation.device

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.extensions.toHexString
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.presentation.gatt.GattExplorerViewModel
import com.example.bleexplorer.presentation.gatt.WriteCharacteristicDialog
import com.example.bleexplorer.presentation.gatt.gattActionsFor
import com.example.bleexplorer.presentation.gatt.gattServiceItems
import com.example.bleexplorer.ui.components.ConnectionProgress
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.SignalStrengthIndicator
import com.example.bleexplorer.ui.theme.MonoTextStyle

/**
 * Device details pane: connection controls, link parameters, advertisement data, Nordic
 * features and the full GATT service list.
 *
 * On compact windows it fills the screen (with a back button); on expanded windows it is the
 * right-hand pane next to the scanner list.
 *
 * @param address device MAC address.
 * @param showBack whether to show a back arrow (single-pane layouts only).
 * @param onBack navigates back to the list.
 * @param onOpenGatt opens the full-screen GATT explorer.
 * @param onOpenTerminal opens the terminal for this device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDetailsScreen(
    address: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenGatt: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
) {
    val viewModel =
        hiltViewModel<DeviceDetailsViewModel, DeviceDetailsViewModel.Factory>(key = "details-$address") {
            it.create(address)
        }
    val gattViewModel =
        hiltViewModel<GattExplorerViewModel, GattExplorerViewModel.Factory>(key = "gatt-$address") {
            it.create(address)
        }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gattState by gattViewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var writeTarget by remember { mutableStateOf<BleCharacteristic?>(null) }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); viewModel.onMessageShown() } }
    LaunchedEffect(gattState.message) { gattState.message?.let { snackbar.showSnackbar(it); gattViewModel.onMessageShown() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBack) IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "Back"
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "connection") { ConnectionCard(state, viewModel) }
                item(key = "signal") { SignalCard(state, viewModel) }
                if (state.connection.state == BleConnectionState.READY) {
                    item(key = "link") { LinkParametersCard(state, viewModel) }
                }
                state.device?.let { device -> item(key = "adv") { AdvertisementCard(device) } }
                if (state.nordic.any || state.nordic.hasDeviceInformation || state.dfu != DfuState.Idle) {
                    item(key = "nordic") { NordicCard(state, viewModel) }
                }
                if (state.connection.state == BleConnectionState.READY) {
                    item(key = "gattHeader") {
                        ServicesHeader(
                            serviceCount = state.connection.services.size,
                            hasChannel = state.connection.services.any { svc -> svc.characteristics.any { it.canNotify || it.canIndicate } },
                            hasNus = NordicUartManager.findEndpoints(state.connection.services) != null,
                            onOpenGatt = { onOpenGatt(address) },
                            onOpenTerminal = { onOpenTerminal(address) },
                        )
                    }
                }
                gattServiceItems(gattState, gattActionsFor(gattViewModel) { writeTarget = it })
            }
        }
    }
    writeTarget?.let { target ->
        WriteCharacteristicDialog(
            target,
            gattState.mtu,
            onDismiss = { writeTarget = null }) { input, format, type ->
            gattViewModel.onWrite(target.ref, input, format, type)
            writeTarget = null
        }
    }
}

/**
 * Name, address, animated status, progress and connect/disconnect/reconnect actions.
 *
 * @param state UI state.
 * @param viewModel ViewModel for actions.
 */
@Composable
private fun ConnectionCard(state: DeviceDetailsUiState, viewModel: DeviceDetailsViewModel) {
    val connection = state.connection
    ElevatedCard(
        Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(state.title, style = MaterialTheme.typography.headlineSmall)
            Text(state.address, style = MonoTextStyle)
            ConnectionStatusIndicator(connection.state)
            ConnectionProgress(connection.state)
            if (connection.reconnectAttempt > 0) {
                Text(
                    "Auto-reconnect attempt ${connection.reconnectAttempt}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            connection.errorMessage?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    connection.state.isIdle -> Button(onClick = viewModel::onConnect) {
                        Text(if (connection.state == BleConnectionState.ERROR) "Reconnect" else "Connect")
                    }

                    else -> OutlinedButton(
                        onClick = viewModel::onDisconnect,
                        enabled = connection.state != BleConnectionState.DISCONNECTING
                    ) {
                        Text(if (connection.state == BleConnectionState.CONNECTING) "Cancel" else "Disconnect")
                    }
                }
                Text(
                    "Bond: ${state.bondState.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (state.bondState == BondState.NONE) TextButton(onClick = viewModel::onPair) {
                    Text(
                        "Pair"
                    )
                }
            }
        }
    }
}

/**
 * Advertised and link RSSI with single and periodic reads.
 *
 * @param state UI state.
 * @param viewModel ViewModel for actions.
 */
@Composable
private fun SignalCard(state: DeviceDetailsUiState, viewModel: DeviceDetailsViewModel) {
    val ready = state.connection.state == BleConnectionState.READY
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Signal", style = MaterialTheme.typography.titleMedium)
            val rssi = state.connection.rssi ?: state.device?.rssi
            if (rssi != null) {
                SignalStrengthIndicator(rssi)
                Text(
                    if (state.connection.rssi != null) "Read from the connected link" else "From the last advertisement",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text("No RSSI yet", style = MaterialTheme.typography.bodyMedium)
            }
            if (ready) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = viewModel::onReadRssi) { Text("Read RSSI") }
                    Text(
                        "Periodic",
                        Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                    Switch(
                        checked = state.rssiPolling,
                        onCheckedChange = { viewModel.onToggleRssiPolling() })
                }
            }
        }
    }
}

/**
 * MTU negotiation, usable payload sizes and connection priority.
 *
 * @param state UI state.
 * @param viewModel ViewModel for actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkParametersCard(state: DeviceDetailsUiState, viewModel: DeviceDetailsViewModel) {
    val mtu = state.connection.mtu
    var requested by rememberSaveable { mutableStateOf(PayloadLimits.MAX_MTU.toString()) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Link parameters", style = MaterialTheme.typography.titleMedium)
            Text("Negotiated MTU: $mtu" + (state.connection.requestedMtu?.let { " (requested $it)" }
                ?: ""))
            Text(
                "Payload per packet: ${PayloadLimits.packetPayload(mtu)} bytes (write without response, notifications)\n" +
                        "Write with response: up to ${PayloadLimits.MAX_ATTRIBUTE_LENGTH} bytes (long write)",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = requested,
                    onValueChange = { requested = it.filter(Char::isDigit).take(3) },
                    label = { Text("MTU (23–517)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = {
                    requested.toIntOrNull()?.let(viewModel::onRequestMtu)
                }) { Text("Request") }
            }
            Text("Connection priority", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ConnectionPriority.entries.forEachIndexed { index, priority ->
                    SegmentedButton(
                        selected = state.connection.connectionPriority == priority,
                        onClick = { viewModel.onSetPriority(priority) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index,
                            ConnectionPriority.entries.size
                        ),
                    ) { Text(priority.label.substringBefore(" ("), maxLines = 1) }
                }
            }
        }
    }
}

/**
 * Parsed advertisement contents.
 *
 * @param device scanned device.
 */
@Composable
private fun AdvertisementCard(device: BleDevice) {
    val adv = device.advertisement
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Advertisement", style = MaterialTheme.typography.titleMedium)
            Text("Type: ${adv.deviceType.label}")
            adv.nordicEvidence?.let {
                Text(
                    "Nordic: $it",
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text("Connectable: ${if (device.isConnectable) "yes" else "no"} · ${device.advertisementCount} packets")
            adv.txPowerLevel?.let { Text("TX power: $it dBm") }
            adv.flags?.let { Text("Flags: 0x%02X".format(it)) }
            adv.appearance?.let { Text("Appearance: 0x%04X".format(it)) }
            adv.serviceUuids.forEach { uuid ->
                Text(
                    "Service: ${UuidNameResolver.serviceName(uuid) ?: ""} ${
                        BleConstants.format(
                            uuid
                        )
                    }", style = MonoTextStyle
                )
            }
            adv.manufacturerData.forEach { (company, data) ->
                Text(
                    "Manufacturer ${
                        UuidNameResolver.companyName(company) ?: "0x%04X".format(
                            company
                        )
                    }: ${data.toHexString()}", style = MonoTextStyle
                )
            }
            adv.serviceData.forEach { (uuid, data) ->
                Text(
                    "Service data ${BleConstants.format(uuid)}: ${data.toHexString()}",
                    style = MonoTextStyle
                )
            }
        }
    }
}

/**
 * Nordic capabilities, Device Information and the DFU workflow.
 *
 * DFU is only offered for Nordic Secure/Legacy DFU targets. Devices exposing SMP (MCUboot,
 * nRF Connect SDK) are told explicitly that this app does not update them.
 *
 * @param state UI state.
 * @param viewModel ViewModel for actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NordicCard(state: DeviceDetailsUiState, viewModel: DeviceDetailsViewModel) {
    val caps = state.nordic
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onStartDfu)
    }
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // DFU works without notifications; the permission only makes progress visible outside the app.
            pickZip.launch(arrayOf("application/zip", "application/octet-stream"))
        }
    ElevatedCard(
        Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nordic features", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOfNotNull(
                    "UART (NUS)".takeIf { caps.hasUart },
                    "Secure DFU".takeIf { caps.hasSecureDfu },
                    "Buttonless DFU".takeIf { caps.hasButtonlessDfu },
                    "Legacy DFU".takeIf { caps.hasLegacyDfu },
                    "LED Button".takeIf { caps.hasLedButton },
                    "Thingy".takeIf { caps.hasThingy },
                    "SMP / MCUboot".takeIf { caps.hasSmp },
                    "Device Information".takeIf { caps.hasDeviceInformation },
                ).forEach { com.example.bleexplorer.presentation.gatt.PropertyBadge(it) }
            }
            if (caps.hasDeviceInformation) {
                TextButton(onClick = viewModel::onReadDeviceInformation) { Text("Read device information") }
                state.deviceInformation?.entries?.forEach { (name, value) ->
                    Text(
                        "$name: $value",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (caps.hasSmp && !caps.supportsNordicDfu) {
                Text(
                    "This device uses SMP (MCUboot / nRF Connect SDK) for firmware updates. SMP updates are not implemented in this app.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            DfuSection(
                state = state.dfu,
                available = caps.supportsNordicDfu,
                onSelectFirmware = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        pickZip.launch(arrayOf("application/zip", "application/octet-stream"))
                    }
                },
                onAbort = viewModel::onAbortDfu,
                onDismiss = viewModel::onDismissDfu,
            )
        }
    }
}

/**
 * DFU controls and progress.
 *
 * @param state DFU state for this device.
 * @param available whether the device exposes a Nordic DFU service.
 * @param onSelectFirmware opens the file picker.
 * @param onAbort aborts a running update.
 * @param onDismiss clears a finished result.
 */
@Composable
private fun DfuSection(
    state: DfuState,
    available: Boolean,
    onSelectFirmware: () -> Unit,
    onAbort: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        DfuState.Idle -> if (available) {
            Text(
                "Firmware update (Nordic DFU): select a DFU .zip package created with nrfutil.",
                style = MaterialTheme.typography.bodySmall
            )
            FilledTonalButton(onClick = onSelectFirmware) { Text("Select firmware…") }
        }

        is DfuState.Running -> {
            Text("DFU: ${state.stage}" + (state.percent?.let { " $it%" }
                ?: "") + if (state.totalParts > 1) " (part ${state.part}/${state.totalParts})" else "")
            if (state.percent != null) {
                LinearProgressIndicator(
                    progress = { state.percent / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "%.1f kB/s".format(state.speedKbps),
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            OutlinedButton(onClick = onAbort) { Text("Abort") }
        }

        is DfuState.Completed -> DfuResult(
            "Firmware updated. The device restarted with the new firmware; reconnect to use it.",
            onDismiss
        )

        is DfuState.Aborted -> DfuResult(
            "Update aborted. The device may stay in bootloader mode until updated.",
            onDismiss
        )

        is DfuState.Failed -> DfuResult("Update failed: ${state.message}", onDismiss)
    }
}

/**
 * Final DFU message with a dismiss action.
 *
 * @param text result description.
 * @param onDismiss clears the result.
 */
@Composable
private fun DfuResult(text: String, onDismiss: () -> Unit) {
    Text(text)
    TextButton(onClick = onDismiss) { Text("OK") }
}

/**
 * Heading for the GATT list with shortcuts to the explorer and terminal.
 *
 * @param serviceCount number of services.
 * @param hasChannel whether any characteristic can notify (terminal usable).
 * @param hasNus whether the Nordic UART Service is present.
 * @param onOpenGatt opens the explorer.
 * @param onOpenTerminal opens the terminal.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServicesHeader(
    serviceCount: Int,
    hasChannel: Boolean,
    hasNus: Boolean,
    onOpenGatt: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("GATT services ($serviceCount)", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenGatt) {
                Icon(Icons.Filled.AccountTree, null)
                Text("  Full-screen explorer")
            }
            if (hasChannel) {
                Button(onClick = onOpenTerminal) {
                    Icon(Icons.Filled.Terminal, null)
                    Text(if (hasNus) "  UART terminal" else "  Terminal")
                }
            }
        }
    }
}
