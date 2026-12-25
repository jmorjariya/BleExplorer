package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.LocalStatusColors
import com.example.bleexplorer.ui.theme.StatusColors
import com.example.bleexplorer.ui.theme.rememberLoop

/** Time one ripple takes to leave the status dot. */
private const val RIPPLE_MILLIS = 1_100

/**
 * Colour for dots, rings and labels that describe a connection.
 *
 * @param state connection state.
 * @return the colour.
 */
fun StatusColors.of(state: BleConnectionState): Color = when (state) {
    BleConnectionState.READY, BleConnectionState.CONNECTED -> connected
    BleConnectionState.CONNECTING,
    BleConnectionState.DISCOVERING_SERVICES,
    BleConnectionState.DISCONNECTING -> connecting

    BleConnectionState.ERROR -> error
    BleConnectionState.DISCONNECTED -> idle
}

/**
 * Tells screen readers about the connection and lets them announce every change.
 *
 * Belongs on something that is always on screen: screen readers do not announce the content of a
 * node that has only just appeared.
 *
 * @param state connection state.
 * @return the modifier.
 */
fun Modifier.announceConnection(state: BleConnectionState): Modifier = semantics {
    contentDescription = "Connection: ${state.label}"
    liveRegion = LiveRegionMode.Polite
}

/**
 * Coloured dot plus label describing the connection state.
 *
 * The dot sends out ripples while the state is changing and the label rolls over to the new
 * one. The label is a polite live region, so screen readers announce connection changes.
 *
 * @param state connection state.
 * @param modifier layout modifier.
 * @param color replaces the state's own colour where that would be hard to read.
 */
@Composable
fun ConnectionStatusIndicator(
    state: BleConnectionState,
    modifier: Modifier = Modifier,
    color: Color = LocalStatusColors.current.of(state),
) {
    val animatedColor by animateColorAsState(
        color,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "connectionColor",
    )
    Row(
        // A single node, so that it is read once and becomes part of a card that contains it.
        modifier = modifier
            .announceConnection(state)
            .clearAndSetSemantics { text = AnnotatedString(state.label) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusDot(animatedColor, active = state.isTransitioning)
        RollingText(state.label, MaterialTheme.typography.labelLarge, color = animatedColor)
    }
}

/**
 * Marks something the device is updating right now, such as an active subscription.
 *
 * @param modifier layout modifier.
 */
@Composable
fun LiveIndicator(modifier: Modifier = Modifier) {
    val color = LocalStatusColors.current.connected
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatusDot(color, active = true)
        Text("Live", style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/**
 * Dot that sends out ripples while [active].
 *
 * @param color dot and ripple colour.
 * @param active whether something is going on.
 */
@Composable
private fun StatusDot(color: Color, active: Boolean) {
    val ripple = rememberLoop(active, RIPPLE_MILLIS)
    Spacer(
        Modifier
            .size(10.dp)
            .drawBehind {
                val radius = size.minDimension / 2
                val rippleAlpha = (1f - ripple.value) / 2
                drawCircle(color.copy(alpha = rippleAlpha), radius * (1f + ripple.value))
                drawCircle(color, radius * 0.8f)
            },
    )
}

/**
 * Progress bar for work of unknown length. Wavy, or a plain bar when motion is reduced.
 *
 * @param modifier layout modifier.
 */
@Composable
fun BusyIndicator(modifier: Modifier = Modifier) {
    if (LocalReducedMotion.current) {
        LinearProgressIndicator(modifier)
    } else {
        LinearWavyProgressIndicator(modifier)
    }
}
