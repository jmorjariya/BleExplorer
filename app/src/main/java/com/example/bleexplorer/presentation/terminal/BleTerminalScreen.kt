package com.example.bleexplorer.presentation.terminal

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.local.LineEnding
import com.example.bleexplorer.data.local.PacketMode
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.presentation.gatt.FormatSelector
import com.example.bleexplorer.presentation.gatt.TimestampFormatter
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.MonoTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Terminal actions, grouped for the stateless content composable. */
data class TerminalActions(
    val onSend: (String) -> Unit = {},
    val onFormat: (DataFormat) -> Unit = {},
    val onLineEnding: (LineEnding) -> Unit = {},
    val onPacketMode: (PacketMode) -> Unit = {},
    val onSelectChannel: (ChannelOption) -> Unit = {},
    val onToggleAutoScroll: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onCopy: (String) -> Unit = {},
)

/**
 * Stateful terminal screen for one device.
 *
 * @param address device MAC address.
 * @param onBack navigates back.
 */
@Composable
fun BleTerminalScreen(address: String, onBack: () -> Unit) {
    val viewModel =
        hiltViewModel<BleTerminalViewModel, BleTerminalViewModel.Factory>(key = "terminal-$address") {
            it.create(address)
        }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val text = viewModel.exportText()
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)
                            ?.use { it.write(text.toByteArray()) }
                    }.isSuccess
                }
                viewModel.message(if (ok) "Log exported" else "Export failed")
            }
        }
    TerminalContent(
        state = state,
        onBack = onBack,
        onMessageShown = viewModel::onMessageShown,
        actions = TerminalActions(
            onSend = viewModel::send,
            onFormat = viewModel::setFormat,
            onLineEnding = viewModel::setLineEnding,
            onPacketMode = viewModel::setPacketMode,
            onSelectChannel = { viewModel.selectChannel(it.channel) },
            onToggleAutoScroll = viewModel::toggleAutoScroll,
            onClear = viewModel::clear,
            onExport = { export.launch("ble-terminal-${address.replace(":", "")}.txt") },
            onCopy = { text ->
                scope.launch {
                    clipboard.setClipEntry(
                        ClipEntry(
                            ClipData.newPlainText(
                                "BLE message",
                                text
                            )
                        )
                    )
                }
                viewModel.message("Copied")
            },
        ),
    )
}

/**
 * Stateless terminal UI.
 *
 * @param state UI state.
 * @param onBack navigates back, or `null` to hide the back button.
 * @param onMessageShown acknowledges the snackbar message.
 * @param actions user actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalContent(
    state: TerminalUiState,
    onBack: (() -> Unit)?,
    onMessageShown: () -> Unit,
    actions: TerminalActions
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); onMessageShown() } }
    var menu by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.deviceName ?: "Terminal")
                        Text(state.address, style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    onBack?.let {
                        IconButton(onClick = it) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                "Back"
                            )
                        }
                    }
                },
                actions = {
                    IconToggleButton(
                        checked = state.autoScroll,
                        onCheckedChange = { actions.onToggleAutoScroll() }) {
                        Icon(
                            Icons.Filled.VerticalAlignBottom,
                            if (state.autoScroll) "Auto-scroll on" else "Auto-scroll off"
                        )
                    }
                    IconButton(onClick = actions.onClear) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            "Clear terminal"
                        )
                    }
                    IconButton(
                        onClick = actions.onExport,
                        enabled = state.messages.isNotEmpty()
                    ) { Icon(Icons.Filled.FileDownload, "Export log") }
                    IconButton(onClick = { menu = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            "Terminal options"
                        )
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        LineEnding.entries.forEach { ending ->
                            DropdownMenuItem(
                                text = { Text("Line ending: ${ending.label}" + if (ending == state.lineEnding) "  ✓" else "") },
                                onClick = { actions.onLineEnding(ending); menu = false },
                            )
                        }
                        HorizontalDivider()
                        PacketMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label + if (mode == state.packetMode) "  ✓" else "") },
                                onClick = { actions.onPacketMode(mode); menu = false },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            StatusRow(state)
            when {
                state.connectionState != BleConnectionState.READY && state.messages.isEmpty() ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(), contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            Icons.Filled.LinkOff,
                            "Not connected",
                            "Connect to the device from the Devices tab to use the terminal."
                        )
                    }

                state.channel == null && state.connectionState == BleConnectionState.READY ->
                    ChannelPicker(
                        state.channelOptions,
                        actions.onSelectChannel,
                        Modifier.weight(1f)
                    )

                else -> MessageList(state, actions.onCopy, Modifier.weight(1f))
            }
            InputBar(state, actions)
        }
    }
}

/**
 * Connection indicator, selected service/characteristics and packet size.
 *
 * @param state UI state.
 */
@Composable
private fun StatusRow(state: TerminalUiState) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConnectionStatusIndicator(state.connectionState, Modifier.weight(1f))
            Text(
                "MTU ${state.mtu} · ${PayloadLimits.packetPayload(state.mtu)} B/packet",
                style = MaterialTheme.typography.labelMedium
            )
        }
        state.channel?.let { ch ->
            Text(
                (if (ch.isNordicUart) "Nordic UART · " else "") +
                        "Service ${BleConstants.format(ch.write.serviceUuid)} · TX→ ${
                            BleConstants.format(
                                ch.write.characteristicUuid
                            )
                        } · RX← ${BleConstants.format(ch.notify.characteristicUuid)}" +
                        if (state.isOpen) "" else " (not subscribed)",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
            )
        }
    }
}

/**
 * Lets the user choose a write/notify pair on devices without NUS.
 *
 * @param options available channels.
 * @param onSelect called with the chosen option.
 * @param modifier layout modifier.
 */
@Composable
private fun ChannelPicker(
    options: List<ChannelOption>,
    onSelect: (ChannelOption) -> Unit,
    modifier: Modifier
) {
    if (options.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            EmptyState(
                Icons.Filled.LinkOff,
                "No usable channel",
                "This device has no characteristic pair that can both send and receive data."
            )
        }
        return
    }
    LazyColumn(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "No Nordic UART Service found. Choose characteristics to use:",
                style = MaterialTheme.typography.titleSmall
            )
        }
        items(options, key = { "${it.channel.write}-${it.channel.notify}" }) { option ->
            Card(onClick = { onSelect(option) }, modifier = Modifier.fillMaxWidth()) {
                Text(option.label, Modifier.padding(16.dp), style = MonoTextStyle)
            }
        }
    }
}

/**
 * Scrollable message list with incoming/outgoing bubbles.
 *
 * @param state UI state.
 * @param onCopy copies a line's text.
 * @param modifier layout modifier.
 */
@Composable
private fun MessageList(state: TerminalUiState, onCopy: (String) -> Unit, modifier: Modifier) {
    val listState = rememberLazyListState()
    val reduced = LocalReducedMotion.current
    LaunchedEffect(state.messages.size, state.autoScroll) {
        if (state.autoScroll && state.messages.isNotEmpty()) {
            if (reduced) listState.scrollToItem(state.messages.lastIndex) else listState.animateScrollToItem(
                state.messages.lastIndex
            )
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("terminalMessages"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(state.messages, key = { it.id }) { message ->
            MessageBubble(
                message,
                state.format,
                onCopy
            )
        }
    }
}

/**
 * One terminal line: incoming left, outgoing right, status centred.
 *
 * @param message the line.
 * @param format display format.
 * @param onCopy copies the rendered text.
 */
@Composable
private fun MessageBubble(message: TerminalMessage, format: DataFormat, onCopy: (String) -> Unit) {
    val text = message.render(format)
    val time = TimestampFormatter.format(message.timestamp)
    when (message.direction) {
        MessageDirection.INFO, MessageDirection.ERROR -> Text(
            "$time  $text",
            style = MaterialTheme.typography.labelSmall,
            color = if (message.direction == MessageDirection.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )

        else -> {
            val incoming = message.direction == MessageDirection.INCOMING
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End
            ) {
                Surface(
                    color = if (incoming) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.widthIn(max = 560.dp),
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                "${if (incoming) "◀ RX" else "▶ TX"} $time · ${message.bytes.size} B",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(text, style = MonoTextStyle)
                        }
                        IconButton(onClick = { onCopy(text) }) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                "Copy message"
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Format selector, input field and send button.
 *
 * @param state UI state.
 * @param actions user actions.
 */
@Composable
private fun InputBar(state: TerminalUiState, actions: TerminalActions) {
    var input by rememberSaveable { mutableStateOf("") }
    val enabled = state.channel != null && state.connectionState == BleConnectionState.READY
    val submit = {
        if (input.isNotEmpty()) {
            actions.onSend(input)
            input = ""
        }
    }
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormatSelector(state.format, actions.onFormat)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    enabled = enabled,
                    placeholder = { Text(if (state.format == DataFormat.HEX) "Hex bytes, e.g. 48 65 6C" else "Message") },
                    textStyle = MonoTextStyle,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminalInput"),
                )
                FilledIconButton(onClick = submit, enabled = enabled && input.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send")
                }
            }
        }
    }
}
