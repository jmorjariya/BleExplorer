package com.example.bleexplorer.presentation.device

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.presentation.gatt.GattActions
import com.example.bleexplorer.presentation.gatt.GattExplorerViewModel
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.presentation.gatt.WriteDialogHost
import com.example.bleexplorer.presentation.gatt.gattActionsFor
import com.example.bleexplorer.presentation.gatt.gattServiceItems
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.ConnectionHaptics
import com.example.bleexplorer.ui.components.SnackbarEffect
import com.example.bleexplorer.ui.components.screenPadding
import com.example.bleexplorer.ui.theme.animatedItem

/** User actions on the device details pane, grouped for the stateless content composable. */
data class DeviceActions(
    val onConnect: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onPair: () -> Unit = {},
    val onReadRssi: () -> Unit = {},
    val onToggleRssiPolling: () -> Unit = {},
    val onRequestMtu: (Int) -> Unit = {},
    val onSetPriority: (ConnectionPriority) -> Unit = {},
    val onReadDeviceInformation: () -> Unit = {},
    val onSelectFirmware: () -> Unit = {},
    val onAbortDfu: () -> Unit = {},
    val onDismissDfu: () -> Unit = {},
    val onOpenGatt: () -> Unit = {},
    val onOpenTerminal: () -> Unit = {},
)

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
    SnackbarEffect(state.message, snackbar, viewModel::onMessageShown)
    SnackbarEffect(gattState.message, snackbar, gattViewModel::onMessageShown)
    val listState = rememberLazyListState()
    AppScaffold(
        title = { Text(state.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        onBack = onBack.takeIf { showBack },
        scrollState = listState,
        snackbar = snackbar,
    ) { padding ->
        DeviceDetailsContent(
            state = state,
            gattState = gattState,
            actions = deviceActionsFor(
                viewModel,
                onSelectFirmware = rememberFirmwarePicker(viewModel::onStartDfu),
                onOpenGatt = { onOpenGatt(address) },
                onOpenTerminal = { onOpenTerminal(address) },
            ),
            gattActions = gattActionsFor(gattViewModel) { writeTarget = it },
            listState = listState,
            bars = padding,
        )
    }
    WriteDialogHost(writeTarget, gattState.mtu, gattViewModel, onClose = { writeTarget = null })
}

/**
 * Builds the [DeviceActions], most of which go to the ViewModel.
 *
 * @param viewModel the ViewModel.
 * @param onSelectFirmware opens the file picker.
 * @param onOpenGatt opens the GATT explorer.
 * @param onOpenTerminal opens the terminal.
 * @return the actions.
 */
private fun deviceActionsFor(
    viewModel: DeviceDetailsViewModel,
    onSelectFirmware: () -> Unit,
    onOpenGatt: () -> Unit,
    onOpenTerminal: () -> Unit,
) = DeviceActions(
    onConnect = viewModel::onConnect,
    onDisconnect = viewModel::onDisconnect,
    onPair = viewModel::onPair,
    onReadRssi = viewModel::onReadRssi,
    onToggleRssiPolling = viewModel::onToggleRssiPolling,
    onRequestMtu = viewModel::onRequestMtu,
    onSetPriority = viewModel::onSetPriority,
    onReadDeviceInformation = viewModel::onReadDeviceInformation,
    onAbortDfu = viewModel::onAbortDfu,
    onDismissDfu = viewModel::onDismissDfu,
    onSelectFirmware = onSelectFirmware,
    onOpenGatt = onOpenGatt,
    onOpenTerminal = onOpenTerminal,
)

/**
 * File picker for DFU packages that first asks for the notification permission.
 *
 * @param onPicked called with the chosen file.
 * @return opens the picker.
 */
@Composable
private fun rememberFirmwarePicker(onPicked: (Uri) -> Unit): () -> Unit {
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onPicked)
    }
    val openPicker = { pickZip.launch(arrayOf("application/zip", "application/octet-stream")) }
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // DFU works without notifications; the permission only makes progress visible outside the app.
            openPicker()
        }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openPicker()
        }
    }
}

/**
 * Stateless device details, used by [DeviceDetailsScreen] and UI tests.
 *
 * @param state UI state.
 * @param gattState state of the GATT list at the end.
 * @param actions user actions on the device.
 * @param gattActions user actions on GATT items.
 * @param modifier layout modifier.
 * @param listState scroll state.
 * @param bars space taken up by bars, which content scrolls under.
 */
@Composable
fun DeviceDetailsContent(
    state: DeviceDetailsUiState,
    gattState: GattUiState,
    actions: DeviceActions,
    gattActions: GattActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bars: PaddingValues = PaddingValues(),
) {
    ConnectionHaptics(state.connection.state)
    val ready = state.connection.state == BleConnectionState.READY
    val showNordic =
        state.nordic.any || state.nordic.hasDeviceInformation || state.dfu != DfuState.Idle
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            state = listState,
            contentPadding = screenPadding(bars),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "connection") { ConnectionCard(state, actions) }
            item(key = "signal") { SignalCard(state, actions, animatedItem()) }
            if (ready) {
                item(key = "link") { LinkParametersCard(state.connection, actions, animatedItem()) }
            }
            state.device?.let { device ->
                item(key = "adv") { AdvertisementCard(device, animatedItem()) }
            }
            if (showNordic) {
                item(key = "nordic") { NordicCard(state, actions, animatedItem()) }
            }
            if (ready) {
                item(key = "gattHeader") {
                    ServicesHeader(state.connection.services, actions, animatedItem())
                }
            }
            gattServiceItems(gattState, gattActions)
        }
    }
}
