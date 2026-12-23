package com.example.bleexplorer.presentation.gatt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.LoadingIndicator
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.MonoTextStyle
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GattExplorerScreen(address: String, onBack: () -> Unit) {
    val viewModel =
        hiltViewModel<GattExplorerViewModel, GattExplorerViewModel.Factory>(key = "gatt-$address") {
            it.create(address)
        }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var writeTarget by remember { mutableStateOf<BleCharacteristic?>(null) }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.onMessageShown() }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GATT Explorer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::onRefreshServices,
                        enabled = state.connectionState == BleConnectionState.READY
                    ) {
                        Icon(Icons.Filled.Refresh, "Rediscover services")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        GattExplorerContent(
            state = state,
            actions = gattActionsFor(viewModel) { writeTarget = it },
            modifier = Modifier.padding(padding),
        )
    }
    writeTarget?.let { target ->
        WriteCharacteristicDialog(
            characteristic = target,
            mtu = state.mtu,
            onDismiss = { writeTarget = null },
            onWrite = { input, format, type ->
                viewModel.onWrite(target.ref, input, format, type)
                writeTarget = null
            },
        )
    }
}

/**
 * Stateless GATT list used by [GattExplorerScreen] and UI tests.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
fun GattExplorerContent(state: GattUiState, actions: GattActions, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("gattList"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ConnectionStatusIndicator(state.connectionState) }
        gattServiceItems(state, actions)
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
    when {
        state.connectionState == BleConnectionState.DISCOVERING_SERVICES ||
                state.connectionState == BleConnectionState.CONNECTING ||
                state.connectionState == BleConnectionState.CONNECTED -> item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                LoadingIndicator(
                    state.connectionState.label
                )
            }
        }

        state.connectionState != BleConnectionState.READY -> item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(
                    Icons.Filled.SearchOff,
                    "Not connected",
                    "Connect to the device to explore its GATT services."
                )
            }
        }

        state.services.isEmpty() -> item {
            EmptyState(
                Icons.Filled.SearchOff,
                "No services",
                "The device reported an empty GATT database."
            )
        }

        else -> items(state.services, key = { "svc-" + it.key() }) { service ->
            ServiceCard(
                service,
                expanded = service.key() in state.expandedServices,
                state = state,
                actions = actions
            )
        }
    }
}

/**
 * Expandable service section showing its characteristics.
 *
 * @param service the service.
 * @param expanded whether characteristics are visible.
 * @param state UI state (values, subscriptions, formats).
 * @param actions user actions.
 */
@Composable
private fun ServiceCard(
    service: BleService,
    expanded: Boolean,
    state: GattUiState,
    actions: GattActions
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    ElevatedCard(
        Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Collapse" else "Expand"
                ) { actions.onToggleService(service.key()) }
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .padding(16.dp)
                .testTag("service-${service.uuid}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    UuidNameResolver.serviceName(service.uuid) ?: "Custom service",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    BleConstants.format(service.uuid),
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${if (service.isPrimary) "Primary" else "Secondary"} service · ${service.characteristics.size} characteristics",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                modifier = Modifier.rotate(rotation)
            )
        }
        AnimatedVisibility(
            expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                service.characteristics.forEach { CharacteristicCard(it, state, actions) }
            }
        }
    }
}

/**
 * One characteristic with property badges, the actions its properties allow, the latest
 * value in the chosen format, recent notifications with timestamps and its descriptors.
 *
 * @param characteristic the characteristic.
 * @param state UI state.
 * @param actions user actions.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CharacteristicCard(
    characteristic: BleCharacteristic,
    state: GattUiState,
    actions: GattActions
) {
    val ref = characteristic.ref
    val busy = ref in state.busy
    val subscription = state.subscriptions[ref] ?: NotificationMode.DISABLED
    val format = state.formats[ref] ?: DataFormat.HEX
    Card(
        Modifier
            .fillMaxWidth()
            .testTag("char-${characteristic.uuid}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                UuidNameResolver.characteristicName(characteristic.uuid) ?: "Custom characteristic",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                BleConstants.format(characteristic.uuid),
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                characteristic.properties.forEach { PropertyBadge(it.label) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Only operations the characteristic actually supports are offered.
                if (characteristic.canRead) FilledTonalButton(
                    onClick = { actions.onRead(ref) },
                    enabled = !busy
                ) { Text("Read") }
                if (characteristic.supportedWriteTypes.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { actions.onRequestWrite(characteristic) },
                        enabled = !busy
                    ) { Text("Write") }
                }
                if (characteristic.canNotify) {
                    val on = subscription == NotificationMode.NOTIFY
                    OutlinedButton(
                        onClick = {
                            actions.onSetNotification(
                                ref,
                                if (on) NotificationMode.DISABLED else NotificationMode.NOTIFY
                            )
                        },
                        enabled = !busy && subscription != NotificationMode.INDICATE,
                    ) { Text(if (on) "Disable notifications" else "Enable notifications") }
                }
                if (characteristic.canIndicate) {
                    val on = subscription == NotificationMode.INDICATE
                    OutlinedButton(
                        onClick = {
                            actions.onSetNotification(
                                ref,
                                if (on) NotificationMode.DISABLED else NotificationMode.INDICATE
                            )
                        },
                        enabled = !busy && subscription != NotificationMode.NOTIFY,
                    ) { Text(if (on) "Disable indications" else "Enable indications") }
                }
            }
            val latest = state.latestValues[ref]
            val history = state.history[ref].orEmpty()
            if (latest != null || history.isNotEmpty()) {
                FormatSelector(format) { actions.onFormatChange(ref, it) }
            }
            latest?.let { value ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small
                ) {
                    Column(
                        Modifier
                            .padding(8.dp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            "${
                                value.source.name.lowercase().replaceFirstChar { it.uppercase() }
                            } · ${TimestampFormatter.format(value.timestamp)} · ${value.value.size} bytes",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        val text = PayloadCodec.decode(value.value, format)
                        if (LocalReducedMotion.current) {
                            Text(
                                text,
                                style = MonoTextStyle,
                                modifier = Modifier.testTag("value-${characteristic.uuid}")
                            )
                        } else {
                            Crossfade(targetState = text, label = "value") {
                                Text(
                                    it,
                                    style = MonoTextStyle,
                                    modifier = Modifier.testTag("value-${characteristic.uuid}")
                                )
                            }
                        }
                    }
                }
            }
            if (history.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Recent updates",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { actions.onClearHistory(ref) }) { Text("Clear") }
                }
                history.take(5).forEach { value ->
                    Text(
                        "${TimestampFormatter.format(value.timestamp)}  ${
                            PayloadCodec.decode(
                                value.value,
                                format
                            )
                        }",
                        style = MonoTextStyle,
                        maxLines = 2,
                    )
                }
            }
            if (characteristic.descriptors.isNotEmpty()) {
                HorizontalDivider()
                characteristic.descriptors.forEach { descriptor ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                UuidNameResolver.descriptorName(descriptor.uuid) ?: "Descriptor",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(BleConstants.format(descriptor.uuid), style = MonoTextStyle)
                            state.descriptorValues[ref to descriptor.uuid]?.let {
                                Text(
                                    PayloadCodec.decode(it, format),
                                    style = MonoTextStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        TextButton(
                            onClick = { actions.onReadDescriptor(ref, descriptor.uuid) },
                            enabled = !busy
                        ) { Text("Read") }
                    }
                }
            }
        }
    }
}

/**
 * Small, non-interactive tonal badge naming a characteristic property.
 *
 * @param label property name.
 */
@Composable
fun PropertyBadge(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * HEX / ASCII / UTF-8 segmented selector.
 *
 * @param selected current format.
 * @param onSelect called with the new format.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSelector(selected: DataFormat, onSelect: (DataFormat) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        DataFormat.entries.forEachIndexed { index, format ->
            SegmentedButton(
                selected = format == selected,
                onClick = { onSelect(format) },
                shape = SegmentedButtonDefaults.itemShape(index, DataFormat.entries.size),
            ) { Text(format.label) }
        }
    }
}
