package com.example.bleexplorer.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.rememberLoop
import kotlin.math.PI
import kotlin.math.sin

/** Time a pulse takes from one end to the other: brisk while connecting, calm once ready. */
private const val BUSY_TRAVEL_MILLIS = 1_300
private const val READY_TRAVEL_MILLIS = 2_800

/** Pulses under way at the same time while connecting. */
private const val BUSY_PULSES = 3

private val LineWidth = 3.dp
private val PulseRadius = 5.dp

/**
 * The phone and the device joined by a line that shows how the connection is doing.
 *
 * Dashed when there is no link, pulses travel along it while connecting (and back while
 * disconnecting), and it fills in once linked. A cross marks a failed connection. Decorative:
 * the state is always shown as text as well.
 *
 * @param type device category, which picks the icon.
 * @param state connection state.
 * @param color line and icon colour.
 * @param accent pulse colour.
 * @param modifier layout modifier.
 */
@Composable
fun ConnectionLink(
    type: AdvertisedDeviceType,
    state: BleConnectionState,
    color: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val linked = state == BleConnectionState.CONNECTED ||
            state == BleConnectionState.DISCOVERING_SERVICES || state == BleConnectionState.READY
    val ready = state == BleConnectionState.READY
    val filled = animateFloatAsState(
        targetValue = if (linked) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "linkFilled",
    )
    val travel = rememberLoop(
        running = state.isTransitioning || ready,
        durationMillis = if (ready) READY_TRAVEL_MILLIS else BUSY_TRAVEL_MILLIS,
    )
    val pulses = when {
        LocalReducedMotion.current -> 0
        state.isTransitioning -> BUSY_PULSES
        ready -> 1
        else -> 0
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EndPoint(Icons.Filled.Smartphone, color)
        Canvas(
            Modifier
                .weight(1f)
                .height(24.dp),
        ) {
            // The phone is on the right in right-to-left layouts, so mirror the line as well.
            scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
                drawLink(color, filled.value.coerceIn(0f, 1f))
                val backwards = state == BleConnectionState.DISCONNECTING
                drawPulses(accent, pulses, travel.value, backwards)
                if (state == BleConnectionState.ERROR) drawCross(accent)
            }
        }
        EndPoint(deviceIcon(type), color)
    }
}

/** Pulses spread evenly along the line, which all travel at the same speed. */
private fun DrawScope.drawPulses(color: Color, count: Int, travel: Float, backwards: Boolean) =
    repeat(count) { index ->
        val progress = (travel + index / count.toFloat()) % 1f
        drawPulse(color, if (backwards) 1f - progress else progress)
    }

/** Round icon at either end of the link. */
@Composable
private fun EndPoint(icon: ImageVector, color: Color) {
    Box(
        Modifier
            .size(56.dp)
            .background(color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
    }
}

/** Dashed line, solid for the first [filled] share of its length. */
private fun DrawScope.drawLink(color: Color, filled: Float) {
    val width = LineWidth.toPx()
    val start = Offset(width / 2, center.y)
    val end = Offset(size.width - width / 2, center.y)
    drawLine(
        color = color.copy(alpha = 0.45f),
        start = start,
        end = end,
        strokeWidth = width,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(width, width * 3)),
    )
    if (filled > 0f) {
        drawLine(
            color,
            start,
            Offset(start.x + (end.x - start.x) * filled, center.y),
            width,
            StrokeCap.Round
        )
    }
}

/** Dot on the line that fades in and out near the ends. */
private fun DrawScope.drawPulse(color: Color, progress: Float) {
    val strength = sin(progress * PI).toFloat()
    val position = Offset(size.width * progress, center.y)
    drawCircle(color.copy(alpha = 0.3f * strength), PulseRadius.toPx() * 1.8f, position)
    drawCircle(color.copy(alpha = strength), PulseRadius.toPx(), position)
}

/** Marks a failed connection in the middle of the line. */
private fun DrawScope.drawCross(color: Color) {
    val arm = 7.dp.toPx()
    val width = LineWidth.toPx()
    listOf(Offset(arm, arm), Offset(arm, -arm)).forEach { diagonal ->
        drawLine(color, center - diagonal, center + diagonal, width, StrokeCap.Round)
    }
}
