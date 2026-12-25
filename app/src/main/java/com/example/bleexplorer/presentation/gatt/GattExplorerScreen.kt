package com.example.bleexplorer.presentation.gatt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.nordic.NordicUuidRegistry
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.components.AppCard
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.IconBadge
import com.example.bleexplorer.ui.components.LoadingIndicator
import com.example.bleexplorer.ui.components.SnackbarEffect
import com.example.bleexplorer.ui.components.screenPadding
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.animatedItem
import com.example.bleexplorer.ui.theme.revealEnter
import com.example.bleexplorer.ui.theme.revealExit
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/** User actions on GATT items. */
data class GattActions(
    val onToggleService: (String) -> Unit = {},
    val onRead: (CharacteristicRef) -> Unit = {},
    val onRequestWrite: (BleCharacteristic) -> Unit = {},
    val onSetNotification: (CharacteristicRef, NotificationMode) -> Unit = { _, _ -> },
    val onFormatChange: (CharacteristicRef, DataFormat) -> Unit = { _, _ -> },
    val onReadDescriptor: (CharacteristicRef, UUID) -> Unit = { _, _ -> },
    val onClearHistory: (CharacteristicRef) -> Unit = {},
)

/** Formatter for notification timestamps (local time with milliseconds). */
val TimestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

/**
 * Builds [GattActions] bound to a [GattExplorerViewModel].
 *
 * @param viewModel the ViewModel.
 * @param onRequestWrite opens the write dialog for a characteristic.
 * @return the actions.
 */
fun gattActionsFor(viewModel: GattExplorerViewModel, onRequestWrite: (BleCharacteristic) -> Unit) =
    GattActions(
        onToggleService = viewModel::onToggleService,
        onRead = viewModel::onRead,
        onRequestWrite = onRequestWrite,
        onSetNotification = viewModel::onSetNotification,
        onFormatChange = viewModel::onFormatChange,
        onReadDescriptor = viewModel::onReadDescriptor,
        onClearHistory = viewModel::onClearHistory,
    )

/**
 * Full-screen GATT explorer for one device.
 *
 * @param address device MAC address.
 * @param onBack navigates back.
 */
@Composable
fun GattExplorerScreen(address: String, onBack: () -> Unit) {
    val viewModel =
        hiltViewModel<GattExplorerViewModel, GattExplorerViewModel.Factory>(key = "gatt-$address") {
            it.create(address)
        }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var writeTarget by remember { mutableStateOf<BleCharacteristic?>(null) }
    SnackbarEffect(state.message, snackbar, viewModel::onMessageShown)
    val listState = rememberLazyListState()
    AppScaffold(
        title = { Text("GATT Explorer") },
        onBack = onBack,
        scrollState = listState,
        actions = {
            IconButton(
                onClick = viewModel::onRefreshServices,
                enabled = state.connectionState == BleConnectionState.READY
            ) {
                Icon(Icons.Filled.Refresh, "Rediscover services")
            }
        },
        snackbar = snackbar,
    ) { padding ->
        GattExplorerContent(
            state = state,
            actions = gattActionsFor(viewModel) { writeTarget = it },
            listState = listState,
            bars = padding,
        )
    }
    WriteDialogHost(writeTarget, state.mtu, viewModel, onClose = { writeTarget = null })
}

/**
 * Stateless GATT list used by [GattExplorerScreen] and UI tests.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 * @param listState scroll state.
 * @param bars space taken up by bars, which content scrolls under.
 */
@Composable
fun GattExplorerContent(
    state: GattUiState,
    actions: GattActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bars: PaddingValues = PaddingValues(),
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .testTag("gattList"),
            state = listState,
            contentPadding = screenPadding(bars),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "status") { ConnectionStatusIndicator(state.connectionState) }
            gattServiceItems(state, actions)
        }
    }
}

/**
 * Adds one expandable card per service to a lazy list. Shared by the GATT explorer and the
 * device details pane so both show identical, fully functional GATT controls.
 *
 * @param state UI state.
 * @param actions user actions.
 */
fun LazyListScope.gattServiceItems(state: GattUiState, actions: GattActions) {
    when (state.connectionState) {
        BleConnectionState.CONNECTING,
        BleConnectionState.CONNECTED,
        BleConnectionState.DISCOVERING_SERVICES -> item(key = "gattLoading") {
            Centered(animatedItem()) { LoadingIndicator(state.connectionState.label) }
        }

        BleConnectionState.READY -> if (state.services.isEmpty()) {
            item(key = "gattEmpty") {
                Centered(animatedItem()) {
                    EmptyState(
                        Icons.Filled.SearchOff,
                        "No services",
                        "The device reported an empty GATT database.",
                    )
                }
            }
        } else {
            items(state.services, key = { "svc-" + it.key() }) { service ->
                ServiceCard(
                    service,
                    expanded = service.key() in state.expandedServices,
                    state = state,
                    actions = actions,
                    modifier = animatedItem(),
                )
            }
        }

        else -> item(key = "gattOffline") {
            Centered(animatedItem()) {
                EmptyState(
                    Icons.Filled.SearchOff,
                    "Not connected",
                    "Connect to the device to explore its GATT services.",
                )
            }
        }
    }
}

/** Centres [content] in the full width of the list. */
@Composable
private fun Centered(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
}

/**
 * Expandable service section showing its characteristics.
 *
 * @param service the service.
 * @param expanded whether characteristics are visible.
 * @param state UI state (values, subscriptions, formats).
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
private fun ServiceCard(
    service: BleService,
    expanded: Boolean,
    state: GattUiState,
    actions: GattActions,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier) {
        ServiceHeader(service, expanded, onClick = { actions.onToggleService(service.key()) })
        AnimatedVisibility(expanded, enter = revealEnter(), exit = revealExit()) {
            Column(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                service.characteristics.forEach { CharacteristicCard(it, state, actions) }
            }
        }
    }
}

/**
 * Service name, UUID and size, with an arrow that turns as the section opens.
 *
 * @param service the service.
 * @param expanded whether the section is open.
 * @param onClick opens or closes the section.
 */
@Composable
private fun ServiceHeader(service: BleService, expanded: Boolean, onClick: () -> Unit) {
    val rotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "chevron",
    )
    val count = service.characteristics.size
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Collapse" else "Expand",
                onClick = onClick,
            )
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(16.dp)
            .testTag("service-${service.uuid}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(serviceIcon(service.uuid))
        Column(Modifier.weight(1f)) {
            Text(
                UuidNameResolver.serviceName(service.uuid) ?: "Custom service",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                BleConstants.format(service.uuid),
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${if (service.isPrimary) "Primary" else "Secondary"} service · " +
                        "$count ${if (count == 1) "characteristic" else "characteristics"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Filled.ExpandMore,
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
        )
    }
}

/**
 * Icon that helps to spot common services in a long list.
 *
 * @param uuid service UUID.
 * @return a specific icon, or a generic one for other services.
 */
private fun serviceIcon(uuid: UUID): ImageVector = when (uuid) {
    BleConstants.uuid16(0x180A) -> Icons.Filled.Info // Device Information
    BleConstants.uuid16(0x180D) -> Icons.Filled.MonitorHeart // Heart Rate
    BleConstants.uuid16(0x180F) -> Icons.Filled.BatteryStd // Battery
    NordicUuidRegistry.NUS_SERVICE -> Icons.Filled.Terminal
    NordicUuidRegistry.SECURE_DFU_SERVICE,
    NordicUuidRegistry.LEGACY_DFU_SERVICE -> Icons.Filled.SystemUpdateAlt

    else -> Icons.Filled.AccountTree
}
