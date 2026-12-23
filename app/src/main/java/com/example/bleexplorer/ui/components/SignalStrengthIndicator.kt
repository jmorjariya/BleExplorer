package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.StatusColors

/**
 * Converts RSSI to a 0–4 bar level using common BLE thresholds.
 *
 * @param rssi received signal strength in dBm.
 * @return 4 (≥ −55), 3 (≥ −67), 2 (≥ −80), 1 (≥ −90) or 0.
 */
fun rssiToLevel(rssi: Int): Int = when {
    rssi >= -55 -> 4
    rssi >= -67 -> 3
    rssi >= -80 -> 2
    rssi >= -90 -> 1
    else -> 0
}

/**
 * Four-bar signal meter with the numeric RSSI.
 *
 * The fill level and colour animate when RSSI changes. Only the canvas redraws during the
 * animation; the composable recomposes only when the *level* changes, not on every dBm
 * fluctuation.
 *
 * @param rssi signal strength in dBm.
 * @param modifier layout modifier.
 * @param showValue whether to show the dBm text.
 */
@Composable
fun SignalStrengthIndicator(rssi: Int, modifier: Modifier = Modifier, showValue: Boolean = true) {
    val level = rssiToLevel(rssi)
    val reduced = LocalReducedMotion.current
    val animatedLevel by animateFloatAsState(
        targetValue = level.toFloat(),
        animationSpec = if (reduced) snap() else tween(400),
        label = "signalLevel",
    )
    val color by animateColorAsState(
        targetValue = when (level) {
            4, 3 -> StatusColors.Connected
            2 -> StatusColors.Connecting
            else -> StatusColors.Error
        },
        label = "signalColor",
    )
    val track = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "Signal $level of 4, $rssi dBm"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(width = 22.dp, height = 16.dp)) {
            drawBars(
                animatedLevel,
                color,
                track
            )
        }
        if (showValue) Text("$rssi dBm", style = MaterialTheme.typography.labelMedium)
    }
}

/** Draws four rising bars, filling them up to [level] (fractional while animating). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(
    level: Float,
    fill: Color,
    track: Color
) {
    val gap = size.width / 12
    val barWidth = (size.width - gap * 3) / 4
    repeat(4) { i ->
        val barHeight = size.height * (i + 1) / 4
        val left = i * (barWidth + gap)
        val filled = (level - i).coerceIn(0f, 1f)
        drawRoundRect(
            color = track,
            topLeft = Offset(left, size.height - barHeight),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(2f, 2f),
        )
        if (filled > 0f) {
            drawRoundRect(
                color = fill,
                topLeft = Offset(left, size.height - barHeight * filled),
                size = Size(barWidth, barHeight * filled),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
    }
}
