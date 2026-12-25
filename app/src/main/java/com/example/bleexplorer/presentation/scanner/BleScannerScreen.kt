package com.example.bleexplorer.presentation.scanner

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.presentation.permissions.BlePermissionController
import com.example.bleexplorer.presentation.permissions.PermissionRequiredState
import com.example.bleexplorer.presentation.permissions.rememberBlePermissionController
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.BleDeviceCard
import com.example.bleexplorer.ui.components.CenteredScreen
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.ShimmerDeviceList
import com.example.bleexplorer.ui.components.SnackbarEffect
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.animatedItem
import kotlinx.coroutines.launch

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
    val listState = rememberLazyListState()
    SnackbarEffect(state.message, snackbar, onMessageShown)
    val scrollToTop = rememberScrollToTop(listState)
    val granted = permissions.status == PermissionStatus.GRANTED
    val canScan = granted && state.availability == BluetoothAvailability.ON
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    AppScaffold(
        title = { Text("BLE Scanner") },
        scrollState = listState,
        actions = {
            ScannerButtons(state, actions, onToggleFilters = {
                showFilters = !showFilters
                // The panel opens at the top of the list, so bring it into view.
                if (showFilters) scrollToTop()
            })
        },
        snackbar = snackbar,
        floatingActionButton = {
            AnimatedVisibility(canScan, enter = popIn(), exit = popOut()) {
                ScanButton(state.scanStatus.isScanning, expanded = atTop, actions.onToggleScan)
            }
        },
    ) { padding ->
        if (granted) {
            UnderBanner(
                bars = padding,
                banner = { BluetoothStatusBanner(state, actions) },
            ) { covered ->
                DeviceList(state, selectedAddress, showFilters, listState, actions, covered)
            }
        } else {
            CenteredScreen(Modifier.padding(padding)) { PermissionRequiredState(permissions) }
        }
    }
}

/**
 * Pins a banner below the title bar and lets the content scroll behind both.
 *
 * @param bars space taken up by bars.
 * @param banner the banner, which may be empty.
 * @param content the content, given the space that the bars and the banner cover.
 */
@Composable
private fun UnderBanner(
    bars: PaddingValues,
    banner: @Composable () -> Unit,
    content: @Composable (covered: PaddingValues) -> Unit,
) {
    var bannerHeight by remember { mutableIntStateOf(0) }
    val height = with(LocalDensity.current) { bannerHeight.toDp() }
    Box(Modifier.fillMaxSize()) {
        content(bars + PaddingValues(top = height))
        Box(
            Modifier
                .padding(bars)
                .onSizeChanged { bannerHeight = it.height },
        ) { banner() }
    }
}

/**
 * Scrolls a list back to its start, at once when motion is reduced.
 *
 * @param listState the list.
 * @return starts scrolling.
 */
@Composable
private fun rememberScrollToTop(listState: LazyListState): () -> Unit {
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    return {
        scope.launch {
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }
}

/**
 * Sort, filter and clear buttons for the title bar.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param onToggleFilters shows or hides the filter panel.
 */
@Composable
private fun ScannerButtons(
    state: ScannerUiState,
    actions: ScannerActions,
    onToggleFilters: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sortTint by animateColorAsState(
        if (state.sortBySignal) scheme.primary else scheme.onSurfaceVariant,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "sortTint",
    )
    IconButton(onClick = actions.onToggleSort) {
        Icon(
            Icons.Filled.SignalCellularAlt,
            contentDescription = if (state.sortBySignal) "Sorted by signal; sort by discovery order" else "Sort by signal strength",
            tint = sortTint,
        )
    }
    IconButton(onClick = onToggleFilters) {
        BadgedBox(badge = { if (state.filter.isActive) Badge() }) {
            Icon(Icons.Filled.FilterList, contentDescription = "Filters")
        }
    }
    IconButton(onClick = actions.onClear, enabled = state.totalDevices > 0) {
        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear results")
    }
}

/** Grows and fades in. */
@Composable
private fun popIn(): EnterTransition = MaterialTheme.motionScheme.let { motion ->
    scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec())
}

/** Shrinks and fades out. */
@Composable
private fun popOut(): ExitTransition = MaterialTheme.motionScheme.let { motion ->
    scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
}

/**
 * Main action. Colour, icon and label change together between "Scan" and "Stop scan", and the
 * label folds away while the list is scrolled so it covers less of it.
 *
 * @param isScanning current scan state.
 * @param expanded whether to show the label.
 * @param onClick toggles scanning.
 */
@Composable
private fun ScanButton(isScanning: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val container by animateColorAsState(
        if (isScanning) scheme.tertiaryFixedDim else scheme.primary, colorSpec, "fabContainer"
    )
    val content by animateColorAsState(
        if (isScanning) scheme.onTertiaryFixed else scheme.onPrimary, colorSpec, "fabContent"
    )
    val enter = popIn()
    val exit = popOut()
    ExtendedFloatingActionButton(
        onClick = onClick,
        // Material 3 clears the label's semantics inside the FAB, so name the action explicitly.
        modifier = Modifier
            .testTag("scanButton")
            .semantics { contentDescription = if (isScanning) "Stop scan" else "Start scan" },
        expanded = expanded,
        containerColor = container,
        contentColor = content,
        icon = {
            AnimatedContent(
                isScanning,
                transitionSpec = { enter togetherWith exit },
                label = "fabIcon",
            ) { scanning ->
                Icon(
                    if (scanning) Icons.Filled.Stop else Icons.Filled.Radar,
                    contentDescription = null,
                )
            }
        },
        text = { Text(if (isScanning) "Stop scan" else "Scan") },
    )
}

/**
 * Something that stops scanning from working.
 *
 * @property icon illustration.
 * @property text explanation.
 * @property actionLabel button text, or `null` when the user cannot fix it here.
 * @property onAction fixes the problem.
 */
private class ScanProblem(
    val icon: ImageVector,
    val text: String,
    val actionLabel: String? = null,
    val onAction: () -> Unit = {},
)

/**
 * Finds the reason scanning cannot work, if any.
 *
 * @param state UI state.
 * @param actions provides the enable/settings actions.
 * @return the problem, or `null`.
 */
private fun scanProblem(state: ScannerUiState, actions: ScannerActions): ScanProblem? = when {
    state.availability == BluetoothAvailability.UNAVAILABLE ->
        ScanProblem(Icons.Filled.BluetoothDisabled, state.availability.label)

    state.availability != BluetoothAvailability.ON -> ScanProblem(
        Icons.Filled.BluetoothDisabled,
        state.availability.label,
        "Turn on",
        actions.onEnableBluetooth,
    )

    state.locationServicesOff -> ScanProblem(
        Icons.Filled.LocationOff,
        "Location services are off; Android 11 and below need them for scanning",
        "Settings",
        actions.onOpenLocationSettings,
    )

    else -> null
}

/**
 * Banner shown when Bluetooth is off/unavailable or location services are required but off.
 *
 * @param state UI state.
 * @param actions provides the enable/settings actions.
 */
@Composable
private fun BluetoothStatusBanner(state: ScannerUiState, actions: ScannerActions) {
    val motion = MaterialTheme.motionScheme
    // AnimatedContent keeps the old banner while it leaves, after the problem is already gone.
    AnimatedContent(
        targetState = scanProblem(state, actions),
        contentKey = { it?.text },
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                    SizeTransform { _, _ -> motion.defaultSpatialSpec() }
        },
        label = "bluetoothBanner",
    ) { problem ->
        if (problem != null) ProblemBanner(problem) else Spacer(Modifier.fillMaxWidth())
    }
}

/**
 * Error-coloured row with an optional button.
 *
 * @param problem what to show.
 */
@Composable
private fun ProblemBanner(problem: ScanProblem) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(problem.icon, contentDescription = null)
            Text(
                problem.text,
                Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            problem.actionLabel?.let { label ->
                TextButton(
                    onClick = problem.onAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                ) { Text(label) }
            }
        }
    }
}

/**
 * Scan header, filters and devices in one scrolling list, so everything stays reachable on
 * small screens.
 *
 * @param state UI state.
 * @param selectedAddress highlighted device.
 * @param showFilters whether the detailed filters are open.
 * @param listState scroll state.
 * @param actions user actions.
 * @param covered space covered by bars and banners, which the list scrolls under.
 */
@Composable
private fun DeviceList(
    state: ScannerUiState,
    selectedAddress: String?,
    showFilters: Boolean,
    listState: LazyListState,
    actions: ScannerActions,
    covered: PaddingValues,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("deviceList"),
        contentPadding = covered + PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { ScanHeader(state) }
        if (showFilters || state.totalDevices > 0 || state.filter.isActive) {
            item(key = "quickFilters") {
                QuickFilters(
                    state.filter,
                    actions.onFilterChange,
                    actions.onResetFilters,
                    animatedItem()
                )
            }
        }
        if (showFilters) {
            item(key = "filterPanel") {
                FilterPanel(state.filter, actions.onFilterChange, animatedItem())
            }
        }
        if (state.devices.isEmpty()) {
            item(key = "placeholder") { ListPlaceholder(state, actions, animatedItem()) }
        }
        items(state.devices, key = { it.address }) { device ->
            BleDeviceCard(
                device = device,
                connectionState = state.connectionStates[device.address]
                    ?: BleConnectionState.DISCONNECTED,
                selected = device.address == selectedAddress,
                onClick = { actions.onDeviceClick(device.address) },
                onConnect = { actions.onConnect(device.address) },
                onDisconnect = { actions.onDisconnect(device.address) },
                modifier = animatedItem(),
            )
        }
    }
}

/**
 * What to show instead of devices: loading cards during a scan, otherwise what to do next.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
private fun ListPlaceholder(
    state: ScannerUiState,
    actions: ScannerActions,
    modifier: Modifier = Modifier,
) {
    if (state.totalDevices == 0 && state.scanStatus.isScanning) {
        ShimmerDeviceList(modifier)
        return
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (state.totalDevices > 0) {
            EmptyState(
                Icons.Filled.FilterList,
                "No matching devices",
                "${state.totalDevices} devices are hidden by your filters.",
                action = { TextButton(onClick = actions.onResetFilters) { Text("Reset filters") } },
            )
        } else {
            EmptyState(
                Icons.Filled.Radar,
                "No devices yet",
                "Tap Scan to discover nearby Bluetooth Low Energy devices.",
            )
        }
    }
}
