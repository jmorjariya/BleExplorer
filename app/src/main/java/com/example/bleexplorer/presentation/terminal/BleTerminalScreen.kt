package com.example.bleexplorer.presentation.terminal

import android.content.ClipData
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.local.LineEnding
import com.example.bleexplorer.data.local.PacketMode
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.nordic.SerialChannel
import com.example.bleexplorer.ui.components.AppCard
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.CenteredScreen
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.SnackbarEffect
import com.example.bleexplorer.ui.components.Tag
import com.example.bleexplorer.ui.components.TagTone
import com.example.bleexplorer.ui.components.rememberLogExport
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.pressScale
import kotlinx.coroutines.launch

/** Height the title, status, some messages and the whole input bar need with normal text. */
private val RoomForEverything = 320.dp

/** Size of the send button while there is nothing to send. */
private const val IDLE_SEND_SCALE = 0.85f

/**
 * Terminal actions, grouped for the stateless content composable.
 *
 * @property onSend sends the input, or returns `false` if it has to be corrected first.
 */
data class TerminalActions(
    val onSend: (String) -> Boolean = { true },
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
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val exportLog = rememberLogExport(viewModel::exportText) { viewModel.message(it) }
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
            onExport = { exportLog("ble-terminal-${address.replace(":", "")}.txt") },
            onCopy = { text ->
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BLE message", text)))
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
@Composable
fun TerminalContent(
    state: TerminalUiState,
    onBack: (() -> Unit)?,
    onMessageShown: () -> Unit,
    actions: TerminalActions
) {
    val snackbar = remember { SnackbarHostState() }
    SnackbarEffect(state.message, snackbar, onMessageShown)
    BoxWithConstraints {
        // In landscape, for example, the keyboard leaves room for little more than the input.
        val justTyping = WindowInsets.isImeVisible &&
                maxHeight < RoomForEverything * LocalDensity.current.fontScale
        AppScaffold(
            title = { TerminalTitle(state) },
            onBack = onBack,
            actions = { TerminalButtons(state, actions) },
            snackbar = snackbar,
            showTitleBar = !justTyping,
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                if (!justTyping) StatusRow(state)
                TerminalBody(state, actions, Modifier.weight(1f))
                InputBar(state, actions, showFormats = !justTyping)
            }
        }
    }
}

/**
 * Messages or, as long as there are none, what to do next.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
private fun TerminalBody(state: TerminalUiState, actions: TerminalActions, modifier: Modifier) {
    val ready = state.connectionState == BleConnectionState.READY
    when {
        ready && state.channel == null ->
            ChannelPicker(state.channelOptions, actions.onSelectChannel, modifier)

        state.messages.isNotEmpty() -> MessageList(state, actions.onCopy, modifier)

        ready -> CenteredScreen(modifier) {
            EmptyState(
                Icons.AutoMirrored.Filled.Chat,
                "No messages yet",
                "Type a message below to send it. Data from the device appears here.",
            )
        }

        else -> CenteredScreen(modifier) {
            EmptyState(
                Icons.Filled.LinkOff,
                "Not connected",
                "Connect to the device from the Devices tab to use the terminal.",
            )
        }
    }
}

/**
 * Device name over its address.
 *
 * @param state UI state.
 */
@Composable
private fun TerminalTitle(state: TerminalUiState) {
    Column {
        Text(state.deviceName ?: "Terminal", maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            state.address,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Auto-scroll, clear and options buttons for the title bar.
 *
 * @param state UI state.
 * @param actions user actions.
 */
@Composable
private fun TerminalButtons(state: TerminalUiState, actions: TerminalActions) {
    IconToggleButton(
        checked = state.autoScroll,
        onCheckedChange = { actions.onToggleAutoScroll() },
    ) {
        Icon(
            Icons.Filled.VerticalAlignBottom,
            if (state.autoScroll) "Auto-scroll on" else "Auto-scroll off",
        )
    }
    IconButton(onClick = actions.onClear, enabled = state.messages.isNotEmpty()) {
        Icon(Icons.Filled.DeleteSweep, "Clear terminal")
    }
    OptionsMenu(state, actions)
}

/**
 * Button with a menu for the log export and how messages are sent.
 *
 * @param state UI state.
 * @param actions user actions.
 */
@Composable
private fun OptionsMenu(state: TerminalUiState, actions: TerminalActions) {
    var open by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        action()
        open = false
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "Terminal options") }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Export log") },
                leadingIcon = { Icon(Icons.Filled.FileDownload, null) },
                onClick = { choose(actions.onExport) },
                enabled = state.messages.isNotEmpty(),
            )
            HorizontalDivider()
            LineEnding.entries.forEach { ending ->
                ChoiceItem("Line ending: ${ending.label}", ending == state.lineEnding) {
                    choose { actions.onLineEnding(ending) }
                }
            }
            HorizontalDivider()
            PacketMode.entries.forEach { mode ->
                ChoiceItem(mode.label, mode == state.packetMode) {
                    choose { actions.onPacketMode(mode) }
                }
            }
        }
    }
}

/**
 * Menu item with a check mark when it is the current choice.
 *
 * @param text label.
 * @param selected whether this is the current choice.
 * @param onClick chooses it.
 */
@Composable
private fun ChoiceItem(text: String, selected: Boolean, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(text) },
    trailingIcon = if (selected) {
        { Icon(Icons.Filled.Check, "Selected") }
    } else {
        null
    },
    onClick = onClick,
)

/**
 * Connection status, channel and packet size on one line, or more where that does not fit.
 *
 * @param state UI state.
 */
@Composable
private fun StatusRow(state: TerminalUiState) {
    val channel = state.channel
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ConnectionStatusIndicator(state.connectionState)
            if (channel?.isNordicUart == true) Tag("Nordic UART", tone = TagTone.TERTIARY)
            if (channel != null && !state.isOpen) Tag("Not subscribed", tone = TagTone.NEUTRAL)
            Tag(
                "MTU ${state.mtu} · ${PayloadLimits.packetPayload(state.mtu)} B/packet",
                tone = TagTone.NEUTRAL,
            )
        }
        channel?.let { ChannelUuids(it) }
    }
}

/**
 * UUIDs the terminal sends to and receives from.
 *
 * @param channel the channel.
 */
@Composable
private fun ChannelUuids(channel: SerialChannel) {
    val service = channel.write.serviceUuid
    val write = channel.write.characteristicUuid
    val notify = channel.notify.characteristicUuid
    val short = BleConstants.abbreviate(listOf(service, write, notify))
    Text(
        "Service ${short[service]} · TX→ ${short[write]} · RX← ${short[notify]}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        CenteredScreen(modifier) {
            EmptyState(
                Icons.Filled.LinkOff,
                "No usable channel",
                "This device has no characteristic pair that can both send and receive data.",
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
            AppCard(onClick = { onSelect(option) }) {
                Text(option.label, Modifier.padding(16.dp), style = MonoTextStyle)
            }
        }
    }
}

/**
 * Format selector, input field and send button.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param showFormats whether there is room for the format selector.
 */
@Composable
private fun InputBar(state: TerminalUiState, actions: TerminalActions, showFormats: Boolean) {
    var input by rememberSaveable { mutableStateOf("") }
    val enabled = state.channel != null && state.connectionState == BleConnectionState.READY
    val submit = {
        if (input.isNotEmpty() && actions.onSend(input)) input = ""
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showFormats) {
                ChoiceRow(DataFormat.entries, state.format, { it.label }, onSelect = actions.onFormat)
            }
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
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminalInput"),
                )
                SendButton(enabled = enabled && input.isNotEmpty(), onClick = submit)
            }
        }
    }
}

/**
 * Send button that grows to full size once there is something to send.
 *
 * @param enabled whether there is something to send.
 * @param onClick sends the input.
 */
@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val scale = animateFloatAsState(
        targetValue = if (enabled) 1f else IDLE_SEND_SCALE,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "sendScale",
    )
    val interactions = remember { MutableInteractionSource() }
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactions,
        modifier = Modifier
            .pressScale(interactions)
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
    ) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
}
