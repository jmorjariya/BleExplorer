package com.example.bleexplorer.presentation.terminal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.presentation.gatt.TimestampFormatter
import com.example.bleexplorer.ui.theme.LocalIsDarkTheme
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.animatedItem
import com.example.bleexplorer.ui.theme.card

/** Radius of the bubble corner that points at the sender. */
private val TailCorner = CornerSize(4.dp)

/** Position of the newest line in the list, which is built from the bottom up. */
private const val NEWEST = 0

/** Space left free on the other side of a bubble, so its direction is visible at a glance. */
private val BubbleInset = 40.dp

/**
 * Scrollable message list with incoming/outgoing bubbles. It is anchored at the newest line, which
 * therefore stays in view when the keyboard makes the list shorter.
 *
 * @param state UI state.
 * @param onCopy copies a line's text.
 * @param modifier layout modifier.
 */
@Composable
internal fun MessageList(
    state: TerminalUiState,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val reduced = LocalReducedMotion.current
    // Keyed on the newest line, because the number of lines stops growing at the log limit.
    LaunchedEffect(state.messages.lastOrNull()?.id, state.autoScroll) {
        if (!state.autoScroll) return@LaunchedEffect
        if (reduced) listState.scrollToItem(NEWEST) else listState.animateScrollToItem(NEWEST)
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("terminalMessages"),
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Top),
    ) {
        items(state.messages.asReversed(), key = { it.id }) { message ->
            when (message.direction) {
                MessageDirection.INCOMING, MessageDirection.OUTGOING ->
                    MessageBubble(message, state.format, onCopy, animatedItem())

                MessageDirection.INFO, MessageDirection.ERROR ->
                    StatusLine(message, state.format, animatedItem())
            }
        }
    }
}

/**
 * Connection event between the messages.
 *
 * @param message the line.
 * @param format display format.
 * @param modifier layout modifier.
 */
@Composable
private fun StatusLine(message: TerminalMessage, format: DataFormat, modifier: Modifier) {
    val failed = message.direction == MessageDirection.ERROR
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (failed) scheme.errorContainer else scheme.surfaceContainerHigh,
            contentColor = if (failed) scheme.onErrorContainer else scheme.onSurfaceVariant,
        ) {
            Text(
                "${TimestampFormatter.format(message.timestamp)}  ${message.render(format)}",
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * One packet: received on the left, sent on the right.
 *
 * @param message the packet.
 * @param format display format.
 * @param onCopy copies the rendered text.
 * @param modifier layout modifier.
 */
@Composable
private fun MessageBubble(
    message: TerminalMessage,
    format: DataFormat,
    onCopy: (String) -> Unit,
    modifier: Modifier,
) {
    val incoming = message.direction == MessageDirection.INCOMING
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large.let {
        if (incoming) it.copy(bottomStart = TailCorner) else it.copy(bottomEnd = TailCorner)
    }
    Box(
        modifier
            .fillMaxWidth()
            .padding(
                start = if (incoming) 0.dp else BubbleInset,
                end = if (incoming) BubbleInset else 0.dp,
            ),
        contentAlignment = if (incoming) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = shape,
            color = if (incoming) scheme.card(LocalIsDarkTheme.current) else scheme.primaryContainer,
            contentColor = if (incoming) scheme.onSurface else scheme.onPrimaryContainer,
            border = if (incoming) BorderStroke(1.dp, scheme.outlineVariant) else null,
        ) {
            val text = message.render(format)
            Row(
                Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f, fill = false)) {
                    MessageInfo(message, incoming)
                    Text(text, style = MonoTextStyle)
                }
                IconButton(onClick = { onCopy(text) }) {
                    Icon(Icons.Filled.ContentCopy, "Copy message", Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Direction, time and size of a packet.
 *
 * @param message the packet.
 * @param incoming whether the device sent it.
 */
@Composable
private fun MessageInfo(message: TerminalMessage, incoming: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            if (incoming) Icons.AutoMirrored.Filled.CallReceived else Icons.AutoMirrored.Filled.CallMade,
            contentDescription = if (incoming) "Received" else "Sent",
            modifier = Modifier.size(12.dp),
        )
        Text(
            "${TimestampFormatter.format(message.timestamp)} · ${message.bytes.size} B",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
