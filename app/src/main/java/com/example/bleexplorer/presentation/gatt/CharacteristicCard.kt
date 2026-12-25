package com.example.bleexplorer.presentation.gatt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.extensions.sizeInWords
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.components.BusyIndicator
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.components.LiveIndicator
import com.example.bleexplorer.ui.components.Tag
import com.example.bleexplorer.ui.components.TagTone
import com.example.bleexplorer.ui.theme.LocalIsDarkTheme
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.inset
import com.example.bleexplorer.ui.theme.revealEnter
import com.example.bleexplorer.ui.theme.revealExit
import java.time.Duration
import java.time.Instant

/** Updates listed below the latest value. */
private const val SHOWN_UPDATES = 5

/** Lines per listed update: enough for a full packet at the default MTU on a narrow phone. */
private const val UPDATE_LINES = 3

/** Values older than this are not highlighted, for example when they are scrolled into view. */
private val FreshFor = Duration.ofSeconds(1)

/** Time the highlight on a new value takes to fade. */
private const val HIGHLIGHT_FADE_MILLIS = 900

/**
 * One characteristic with property tags, the actions its properties allow, the latest value in
 * the chosen format, recent notifications with timestamps and its descriptors.
 *
 * @param characteristic the characteristic.
 * @param state UI state.
 * @param actions user actions.
 */
@Composable
internal fun CharacteristicCard(
    characteristic: BleCharacteristic,
    state: GattUiState,
    actions: GattActions,
) {
    val ref = characteristic.ref
    val busy = ref in state.busy
    val subscription = state.subscriptions[ref] ?: NotificationMode.DISABLED
    val format = state.formats[ref] ?: DataFormat.HEX
    val latest = state.latestValues[ref]
    val history = state.history[ref].orEmpty()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("char-${characteristic.uuid}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.inset(LocalIsDarkTheme.current),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CharacteristicTitle(characteristic, live = subscription != NotificationMode.DISABLED)
            PropertyTags(characteristic.properties)
            AnimatedVisibility(busy, enter = revealEnter(), exit = revealExit()) {
                BusyIndicator(Modifier.fillMaxWidth())
            }
            CharacteristicButtons(characteristic, subscription, busy, actions)
            if (latest != null || history.isNotEmpty()) {
                ChoiceRow(DataFormat.entries, format, { it.label }) {
                    actions.onFormatChange(ref, it)
                }
            }
            latest?.let { LatestValue(it, format) }
            if (history.isNotEmpty()) {
                RecentUpdates(history, format, onClear = { actions.onClearHistory(ref) })
            }
            if (characteristic.descriptors.isNotEmpty()) {
                Descriptors(characteristic, state, format, busy, actions)
            }
        }
    }
}

/**
 * Name and UUID, with a marker while the device is sending updates.
 *
 * @param characteristic the characteristic.
 * @param live whether notifications or indications are switched on.
 */
@Composable
private fun CharacteristicTitle(characteristic: BleCharacteristic, live: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                UuidNameResolver.characteristicName(characteristic.uuid) ?: "Custom characteristic",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                BleConstants.format(characteristic.uuid),
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(live, enter = revealEnter(), exit = revealExit()) { LiveIndicator() }
    }
}

/**
 * Properties, coloured by the direction data flows: out of the device, into it, or pushed.
 *
 * @param properties what the characteristic supports.
 */
@Composable
private fun PropertyTags(properties: Set<CharacteristicProperty>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        properties.forEach { property ->
            Tag(
                property.label,
                tone = when (property) {
                    CharacteristicProperty.READ -> TagTone.SECONDARY
                    CharacteristicProperty.WRITE,
                    CharacteristicProperty.WRITE_WITHOUT_RESPONSE,
                    CharacteristicProperty.SIGNED_WRITE -> TagTone.TERTIARY

                    CharacteristicProperty.NOTIFY,
                    CharacteristicProperty.INDICATE -> TagTone.PRIMARY

                    CharacteristicProperty.BROADCAST,
                    CharacteristicProperty.EXTENDED_PROPERTIES -> TagTone.NEUTRAL
                },
            )
        }
    }
}

/**
 * Read, write and subscribe buttons. Only operations the characteristic supports are offered.
 *
 * @param characteristic the characteristic.
 * @param subscription current subscription.
 * @param busy whether an operation is running.
 * @param actions user actions.
 */
@Composable
private fun CharacteristicButtons(
    characteristic: BleCharacteristic,
    subscription: NotificationMode,
    busy: Boolean,
    actions: GattActions,
) {
    val ref = characteristic.ref
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (characteristic.canRead) {
            FilledTonalButton(onClick = { actions.onRead(ref) }, enabled = !busy) { Text("Read") }
        }
        if (characteristic.supportedWriteTypes.isNotEmpty()) {
            FilledTonalButton(
                onClick = { actions.onRequestWrite(characteristic) },
                enabled = !busy,
            ) { Text("Write") }
        }
        if (characteristic.canNotify) {
            SubscribeButton("notifications", NotificationMode.NOTIFY, subscription, busy) {
                actions.onSetNotification(ref, it)
            }
        }
        if (characteristic.canIndicate) {
            SubscribeButton("indications", NotificationMode.INDICATE, subscription, busy) {
                actions.onSetNotification(ref, it)
            }
        }
    }
}

/**
 * Switches one kind of subscription on or off. Disabled while the other kind is active.
 *
 * @param what name of the updates, e.g. "notifications".
 * @param mode subscription this button controls.
 * @param current active subscription.
 * @param busy whether an operation is running.
 * @param onChange called with the new subscription.
 */
@Composable
private fun SubscribeButton(
    what: String,
    mode: NotificationMode,
    current: NotificationMode,
    busy: Boolean,
    onChange: (NotificationMode) -> Unit,
) {
    val on = current == mode
    OutlinedButton(
        onClick = { onChange(if (on) NotificationMode.DISABLED else mode) },
        enabled = !busy && (on || current == NotificationMode.DISABLED),
    ) { Text(if (on) "Disable $what" else "Enable $what") }
}

/**
 * Latest value with its source, time and size. A value that just arrived is highlighted.
 *
 * @param value the value.
 * @param format display format.
 */
@Composable
private fun LatestValue(value: CharacteristicValue, format: DataFormat) {
    val resting = MaterialTheme.colorScheme.surfaceContainerLowest
    val highlighted = MaterialTheme.colorScheme.primaryContainer
    val highlight = remember { Animatable(0f) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(value) {
        if (reduced || value.timestamp < Instant.now() - FreshFor) return@LaunchedEffect
        highlight.snapTo(1f)
        highlight.animateTo(0f, tween(HIGHLIGHT_FADE_MILLIS))
    }
    val source = value.source.name.lowercase().replaceFirstChar { it.uppercase() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .drawBehind { drawRect(lerp(resting, highlighted, highlight.value)) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            "$source · ${TimestampFormatter.format(value.timestamp)} · ${value.value.sizeInWords()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            PayloadCodec.decode(value.value, format),
            style = MonoTextStyle,
            modifier = Modifier.testTag("value-${value.ref.characteristicUuid}"),
        )
    }
}

/**
 * The last few notifications or indications, newest first.
 *
 * @param history received values, newest first.
 * @param format display format.
 * @param onClear clears the list.
 */
@Composable
private fun RecentUpdates(
    history: List<CharacteristicValue>,
    format: DataFormat,
    onClear: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Recent updates",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) { Text("Clear") }
        }
        val timeStyle = SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)
        history.take(SHOWN_UPDATES).forEach { value ->
            Text(
                buildAnnotatedString {
                    withStyle(timeStyle) { append(TimestampFormatter.format(value.timestamp)) }
                    append("  ${PayloadCodec.decode(value.value, format)}")
                },
                style = MonoTextStyle,
                maxLines = UPDATE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Descriptors with their last read value and a read button.
 *
 * @param characteristic owner of the descriptors.
 * @param state UI state.
 * @param format display format.
 * @param busy whether an operation is running.
 * @param actions user actions.
 */
@Composable
private fun Descriptors(
    characteristic: BleCharacteristic,
    state: GattUiState,
    format: DataFormat,
    busy: Boolean,
    actions: GattActions,
) {
    val ref = characteristic.ref
    HorizontalDivider()
    characteristic.descriptors.forEach { descriptor ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    UuidNameResolver.descriptorName(descriptor.uuid) ?: "Descriptor",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    BleConstants.format(descriptor.uuid),
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.descriptorValues[ref to descriptor.uuid]?.let {
                    Text(
                        PayloadCodec.decode(it, format),
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(
                onClick = { actions.onReadDescriptor(ref, descriptor.uuid) },
                enabled = !busy,
            ) { Text("Read") }
        }
    }
}
