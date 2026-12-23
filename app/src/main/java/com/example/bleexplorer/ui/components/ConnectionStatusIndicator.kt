package com.example.bleexplorer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.theme.LocalIsDarkTheme
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.StatusColors

/**
 * Maps a connection state to its status colour.
 *
 * @param state connection state.
 * @param dark whether the dark palette is active.
 * @return colour for dots and accents.
 */
fun connectionColor(state: BleConnectionState, dark: Boolean): Color = when (state) {
    BleConnectionState.READY, BleConnectionState.CONNECTED -> if (dark) StatusColors.ConnectedDark else StatusColors.Connected
    BleConnectionState.CONNECTING, BleConnectionState.DISCOVERING_SERVICES, BleConnectionState.DISCONNECTING -> StatusColors.Connecting
    BleConnectionState.ERROR -> if (dark) StatusColors.ErrorDark else StatusColors.Error
    BleConnectionState.DISCONNECTED -> StatusColors.Idle
}

/**
 * Coloured dot plus label describing the connection state.
 *
 * Uses [updateTransition] so colour changes are animated together, a pulsing dot while
 * the state is transitioning, and [AnimatedContent] to cross-fade the label. The label is a
 * polite live region so screen readers announce connection changes.
 *
 * @param state connection state.
 * @param modifier layout modifier.
 */
@Composable
fun ConnectionStatusIndicator(state: BleConnectionState, modifier: Modifier = Modifier) {
    val dark = LocalIsDarkTheme.current
    val transition = updateTransition(targetState = state, label = "connection")
    val color by transition.animateColor(label = "connectionColor") { connectionColor(it, dark) }
    val pulsing = state.isTransitioning && !LocalReducedMotion.current
    val pulseScale = if (pulsing) {
        val infinite = rememberInfiniteTransition(label = "connectionPulse")
        infinite.animateFloat(
            0.7f,
            1.2f,
            infiniteRepeatable(tween(600), RepeatMode.Reverse),
            label = "scale"
        ).value
    } else {
        1f
    }
    Row(
        modifier = modifier.semantics {
            contentDescription = "Connection: ${state.label}"
            liveRegion = LiveRegionMode.Polite
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .scale(pulseScale)
                .background(color, CircleShape),
        )
        AnimatedContent(
            targetState = state.label,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "connectionLabel",
        ) { label ->
            Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

/**
 * Indeterminate progress bar visible only while connecting, discovering or disconnecting.
 *
 * @param state connection state.
 * @param modifier layout modifier.
 */
@Composable
fun ConnectionProgress(state: BleConnectionState, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = state.isTransitioning,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
