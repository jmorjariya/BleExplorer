package com.example.bleexplorer.presentation.scanner

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.presentation.permissions.BlePermissionController
import com.example.bleexplorer.presentation.permissions.PermissionRequiredState
import com.example.bleexplorer.presentation.permissions.rememberBlePermissionController
import com.example.bleexplorer.ui.components.BleDeviceCard
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.ScanningAnimation
import com.example.bleexplorer.ui.components.ShimmerDeviceList
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay

/** Callbacks raised by [ScannerContent], grouped to keep signatures readable. */
data class ScannerActions(
    val onToggleScan: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onToggleSort: () -> Unit = {},
    val onFilterChange: ((ScanFilterState) -> ScanFilterState) -> Unit = {},
    val onResetFilters: () -> Unit = {},
    val onDeviceClick: (String) -> Unit = {},
    val onConnect: (String) -> Unit = {},
    val onDisconnect: (String) -> Unit = {},
    val onEnableBluetooth: () -> Unit = {},
    val onOpenLocationSettings: () -> Unit = {},
)

/**
 * Stateful scanner pane: wires [BleScannerViewModel], permissions and system intents to
 * [ScannerContent].
 *
 * @param viewModel scanner ViewModel.
 * @param selectedAddress device currently open in the detail pane, highlighted in the list.
 * @param onDeviceClick opens a device's details.
 */
@Composable
fun BleScannerScreen(
    viewModel: BleScannerViewModel,
    selectedAddress: String?,
    onDeviceClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberBlePermissionController(
        state.permissionsRequested,
        viewModel::onPermissionsRequested
    )
    val enableBluetooth =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    ScannerContent(
        state = state,
        permissions = permissions,
        selectedAddress = selectedAddress,
        onMessageShown = viewModel::onMessageShown,
        actions = ScannerActions(
            onToggleScan = viewModel::onToggleScan,
            onClear = viewModel::onClearResults,
            onToggleSort = viewModel::onToggleSort,
            onFilterChange = viewModel::onFilterChange,
            onResetFilters = viewModel::onResetFilters,
            onDeviceClick = onDeviceClick,
            onConnect = viewModel::onConnect,
            onDisconnect = viewModel::onDisconnect,
            onEnableBluetooth = {
                // ACTION_REQUEST_ENABLE needs BLUETOOTH_CONNECT on Android 12+; the button is
                // only reachable once permissions are granted.
                runCatching { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                    .onFailure { viewModel.onPermissionError("Could not open the Bluetooth dialog") }
            },
            onOpenLocationSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                    )
                )
            },
        ),
    )
}

/**
 * Stateless scanner UI, used directly by UI tests.
 *
 * @param state UI state.
 * @param permissions permission controller (status decides whether the list is shown).
 * @param selectedAddress highlighted device.
 * @param onMessageShown acknowledges [ScannerUiState.message].
 * @param actions user actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerContent(
    state: ScannerUiState,
    permissions: BlePermissionController,
    selectedAddress: String?,
    onMessageShown: () -> Unit,
    actions: ScannerActions,
) {
    val snackbar = remember { SnackbarHostState() }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            onMessageShown()
        }
    }
    val granted = permissions.status == PermissionStatus.GRANTED
    val bluetoothOn = state.availability == BluetoothAvailability.ON
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BLE Scanner") },
                actions = {
                    IconButton(onClick = actions.onToggleSort) {
                        Icon(
                            Icons.Filled.SignalCellularAlt,
                            contentDescription = if (state.sortBySignal) "Sorted by signal; sort by discovery order" else "Sort by signal strength",
                            tint = if (state.sortBySignal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showFilters = !showFilters }) {
                        BadgedBox(badge = { if (state.filter.isActive) Badge() }) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filters")
                        }
                    }
                    IconButton(onClick = actions.onClear, enabled = state.totalDevices > 0) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear results")
                    }
                },
            )
        },
        floatingActionButton = {
            if (granted && bluetoothOn) ScanButton(
                state.scanStatus.isScanning,
                actions.onToggleScan
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (!granted) {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { PermissionRequiredState(permissions) }
                return@Column
            }
            BluetoothStatusBanner(state, actions)
            ScanHeader(state)
            AnimatedVisibility(
                visible = showFilters,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                FilterPanel(state.filter, actions.onFilterChange, actions.onResetFilters)
            }
            DeviceList(state, selectedAddress, actions)
        }
    }
}

/**
 * Extended FAB whose icon and label animate between "Scan" and "Stop"; the radar icon
 * rotates while scanning.
 *
 * @param isScanning current scan state.
 * @param onClick toggles scanning.
 */
@Composable
private fun ScanButton(isScanning: Boolean, onClick: () -> Unit) {
    val rotation = if (isScanning && !LocalReducedMotion.current) {
        rememberInfiniteTransition(label = "fabSpin")
            .animateFloat(
                0f,
                360f,
                infiniteRepeatable(tween(1_600, easing = LinearEasing), RepeatMode.Restart),
                label = "spin"
            )
            .value
    } else {
        0f
    }
    ExtendedFloatingActionButton(
        onClick = onClick,
        // Material 3 clears the label's semantics inside the FAB, so name the action explicitly.
        modifier = Modifier
            .testTag("scanButton")
            .semantics { contentDescription = if (isScanning) "Stop scan" else "Start scan" },
        icon = {
            AnimatedContent(
                isScanning,
                transitionSpec = { scaleIn() togetherWith scaleOut() },
                label = "fabIcon"
            ) { scanning ->
                if (scanning) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                } else {
                    Icon(
                        Icons.Filled.Radar,
                        contentDescription = null,
                        modifier = Modifier.rotate(rotation)
                    )
                }
            }
        },
        text = {
            AnimatedContent(
                isScanning,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "fabText"
            ) { scanning ->
                Text(if (scanning) "Stop scan" else "Scan")
            }
        },
        expanded = true,
    )
}

/**
 * Banner shown when Bluetooth is off/unavailable or location services are required but off.
 *
 * @param state UI state.
 * @param actions provides the enable/settings actions.
 */
@Composable
private fun BluetoothStatusBanner(state: ScannerUiState, actions: ScannerActions) {
    val problem = when {
        state.availability == BluetoothAvailability.UNAVAILABLE -> Triple(
            Icons.Filled.BluetoothDisabled,
            state.availability.label,
            null
        )

        state.availability != BluetoothAvailability.ON ->
            Triple(
                Icons.Filled.BluetoothDisabled,
                state.availability.label,
                "Turn on" to actions.onEnableBluetooth
            )

        state.locationServicesOff ->
            Triple(
                Icons.Filled.LocationOff,
                "Location services are off; Android 11 and below need them for scanning",
                "Settings" to actions.onOpenLocationSettings
            )

        else -> null
    }
    AnimatedVisibility(
        visible = problem != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        problem ?: return@AnimatedVisibility
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Row(
                Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    problem.first,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    problem.second,
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                problem.third?.let { (label, action) -> TextButton(onClick = action) { Text(label) } }
            }
        }
    }
}

/**
 * Radar animation, scan status, elapsed time and device count.
 *
 * @param state UI state.
 */
@Composable
private fun ScanHeader(state: ScannerUiState) {
    val status = state.scanStatus
    val elapsedSeconds by produceState(0L, status.isScanning, status.startedAtMillis) {
        val start = status.startedAtMillis ?: return@produceState
        while (status.isScanning) {
            value = (System.currentTimeMillis() - start) / 1000
            delay(1_000)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScanningAnimation(isScanning = status.isScanning, size = 72.dp)
        Column(Modifier.weight(1f)) {
            val headline = when {
                status.isScanning -> "Scanning… ${elapsedSeconds}s" + (status.timeoutMillis?.let { " / ${it / 1000}s" }
                    ?: "")

                status.errorMessage != null -> "Scan stopped"
                status.stoppedByTimeout -> "Scan finished (timeout)"
                else -> "Not scanning"
            }
            Text(headline, style = MaterialTheme.typography.titleMedium)
            val count = if (state.devices.size == state.totalDevices) {
                "${state.totalDevices} devices"
            } else {
                "${state.devices.size} of ${state.totalDevices} devices (filtered)"
            }
            Text(
                count,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("deviceCount")
            )
            status.errorMessage?.takeIf { !status.isScanning }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Filter controls: text fields, RSSI range slider and toggle chips.
 *
 * @param filter current filters.
 * @param onChange applies a filter transformation.
 * @param onReset resets all filters.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterPanel(
    filter: ScanFilterState,
    onChange: ((ScanFilterState) -> ScanFilterState) -> Unit,
    onReset: () -> Unit
) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val keyboard = KeyboardOptions(imeAction = ImeAction.Next)
            OutlinedTextField(
                filter.name,
                { v -> onChange { it.copy(name = v) } },
                label = { Text("Device name") },
                singleLine = true,
                keyboardOptions = keyboard,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                filter.address,
                { v -> onChange { it.copy(address = v) } },
                label = { Text("MAC address") },
                singleLine = true,
                keyboardOptions = keyboard,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                filter.serviceUuid,
                { v -> onChange { it.copy(serviceUuid = v) } },
                label = { Text("Service UUID (e.g. 180D)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            RssiRangeSlider(
                filter.minRssi,
                filter.maxRssi
            ) { min, max -> onChange { it.copy(minRssi = min, maxRssi = max) } }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    8.dp
                )
            ) {
                FilterChip(
                    filter.nordicOnly,
                    { onChange { it.copy(nordicOnly = !it.nordicOnly) } },
                    label = { Text("Nordic only") })
                FilterChip(
                    filter.hideUnnamed,
                    { onChange { it.copy(hideUnnamed = !it.hideUnnamed) } },
                    label = { Text("Hide unnamed") })
                TextButton(onClick = onReset, enabled = filter.isActive) { Text("Reset") }
            }
        }
    }
}

/**
 * RSSI range selector. The slider keeps its own state while dragging (so the label updates
 * live) and commits the range to the filter when the drag ends, avoiding a refilter of the
 * device list on every pixel of movement.
 *
 * @param min current lower bound in dBm.
 * @param max current upper bound in dBm.
 * @param onCommit called with the new bounds when the user lets go.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RssiRangeSlider(min: Int, max: Int, onCommit: (Int, Int) -> Unit) {
    val state = remember(min, max) { RangeSliderState(min.toFloat(), max.toFloat(), 0, -100f..0f) }
    Text(
        "RSSI ${state.startValue.toInt()} to ${state.endValue.toInt()} dBm",
        style = MaterialTheme.typography.labelLarge
    )
    RangeSlider(
        state = state,
        onValueChange = { range ->
            state.startValue = range.start
            state.endValue = range.endInclusive
        },
        onValueChangeFinished = { onCommit(state.startValue.toInt(), state.endValue.toInt()) },
    )
}

/**
 * Device list with animated item placement, or an empty state.
 *
 * @param state UI state.
 * @param selectedAddress highlighted device.
 * @param actions user actions.
 */
@Composable
private fun DeviceList(state: ScannerUiState, selectedAddress: String?, actions: ScannerActions) {
    if (state.devices.isEmpty()) {
        // While scanning with nothing discovered yet, show shimmering skeleton cards instead of
        // a static message so the screen reads as actively working.
        if (state.totalDevices == 0 && state.scanStatus.isScanning) {
            ShimmerDeviceList()
            return
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                state.totalDevices > 0 -> EmptyState(
                    Icons.Filled.FilterList,
                    "No matching devices",
                    "${state.totalDevices} devices are hidden by your filters.",
                    action = { TextButton(onClick = actions.onResetFilters) { Text("Reset filters") } },
                )

                else -> EmptyState(
                    Icons.Filled.Radar,
                    "No devices yet",
                    "Tap Scan to discover nearby Bluetooth Low Energy devices."
                )
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("deviceList"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.devices, key = { it.address }) { device ->
            BleDeviceCard(
                device = device,
                connectionState = state.connectionStates[device.address]
                    ?: BleConnectionState.DISCONNECTED,
                selected = device.address == selectedAddress,
                onClick = { actions.onDeviceClick(device.address) },
                onConnect = { actions.onConnect(device.address) },
                onDisconnect = { actions.onDisconnect(device.address) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}
