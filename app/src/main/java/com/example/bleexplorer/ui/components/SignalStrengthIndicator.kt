package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalStatusColors
import com.example.bleexplorer.ui.theme.StatusColors
import com.example.bleexplorer.ui.theme.tabularNumbers

/** RSSI range that fills the gauge and spans the radar, in dBm. */
private const val FARTHEST_RSSI = -100
private const val NEAREST_RSSI = -40

/** Bars in the compact meter, and the height of the first one relative to the last. */
private const val BAR_COUNT = 4
private const val SHORTEST_BAR = 0.4f

/** The gauge grows with the font size up to this factor, so that its text fits inside. */
private const val MAX_GAUGE_SCALE = 1.6f

/** The gauge is a ring that is open at the bottom. */
private const val GAUGE_START = 135f
private const val GAUGE_SWEEP = 270f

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
 * Describes a signal level for people who do not think in dBm.
 *
 * @param level level from [rssiToLevel].
 * @return a short description.
 */
fun signalQuality(level: Int): String = when (level) {
    4 -> "Excellent"
    3 -> "Good"
    2 -> "Fair"
    1 -> "Weak"
    else -> "Very weak"
}

/**
 * Places RSSI within the usual BLE range.
 *
 * @param rssi signal strength in dBm.
 * @return 0 (barely in range) to 1 (right next to the phone).
 */
fun signalFraction(rssi: Int): Float =
    ((rssi - FARTHEST_RSSI).toFloat() / (NEAREST_RSSI - FARTHEST_RSSI)).coerceIn(0f, 1f)

/** Colour for a level from [rssiToLevel]. */
private fun StatusColors.ofSignal(level: Int): Color = when {
    level >= 3 -> connected
    level == 2 -> connecting
    else -> error
}

/** Signal colour that fades when the level changes. */
@Composable
private fun animatedSignalColor(level: Int): State<Color> = animateColorAsState(
    LocalStatusColors.current.ofSignal(level),
    MaterialTheme.motionScheme.defaultEffectsSpec(),
    label = "signalColor",
)

/**
 * Compact four-bar meter above the RSSI value.
 *
 * Fill and colour animate when the level changes, not on every dBm of fluctuation.
 *
 * @param rssi signal strength in dBm.
 * @param modifier layout modifier.
 */
@Composable
fun SignalStrengthIndicator(rssi: Int, modifier: Modifier = Modifier) {
    val level = rssiToLevel(rssi)
    val filled = animateFloatAsState(
        targetValue = level.toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "signalLevel",
    )
    val color by animatedSignalColor(level)
    val track = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "Signal $level of $BAR_COUNT, $rssi dBm"
        },
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.size(width = 26.dp, height = 18.dp)) {
            drawBars(filled.value, color, track)
        }
        Text(
            "$rssi dBm",
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Large gauge with the RSSI value and a plain-language rating.
 *
 * @param rssi signal strength in dBm.
 * @param modifier layout modifier.
 * @param size diameter at the normal font size.
 */
@Composable
fun SignalGauge(rssi: Int, modifier: Modifier = Modifier, size: Dp = 136.dp) {
    val level = rssiToLevel(rssi)
    val fraction = animateFloatAsState(
        targetValue = signalFraction(rssi),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "gaugeFraction",
    )
    val color by animatedSignalColor(level)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier
            .size(size * LocalDensity.current.fontScale.coerceIn(1f, MAX_GAUGE_SCALE))
            .clearAndSetSemantics {
                contentDescription = "Signal ${signalQuality(level)}, $rssi dBm"
            }
            .drawBehind {
                drawGauge(track, 1f)
                drawGauge(color, fraction.value.coerceIn(0f, 1f))
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$rssi", style = MaterialTheme.typography.headlineMedium.tabularNumbers())
            Text(
                "dBm",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                signalQuality(level),
                style = MaterialTheme.typography.labelLarge,
                color = color,
            )
        }
    }
}

/** Draws rising bars, filled up to [level], which is fractional while animating. */
private fun DrawScope.drawBars(level: Float, fill: Color, track: Color) {
    val gap = size.width / 10
    val barWidth = (size.width - gap * (BAR_COUNT - 1)) / BAR_COUNT
    val corner = CornerRadius(barWidth / 2)
    repeat(BAR_COUNT) { index ->
        val barHeight =
            size.height * (SHORTEST_BAR + (1f - SHORTEST_BAR) * index / (BAR_COUNT - 1))
        val left = index * (barWidth + gap)
        val filledHeight = barHeight * (level - index).coerceIn(0f, 1f)
        drawRoundRect(
            track,
            Offset(left, size.height - barHeight),
            Size(barWidth, barHeight),
            corner
        )
        if (filledHeight > 0f) {
            drawRoundRect(
                fill,
                Offset(left, size.height - filledHeight),
                Size(barWidth, filledHeight),
                corner
            )
        }
    }
}

/** Draws the first [fraction] of the gauge ring. */
private fun DrawScope.drawGauge(color: Color, fraction: Float) {
    if (fraction <= 0f) return
    val width = 11.dp.toPx()
    drawArc(
        color = color,
        startAngle = GAUGE_START,
        sweepAngle = GAUGE_SWEEP * fraction,
        useCenter = false,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        style = Stroke(width, cap = StrokeCap.Round),
    )
}
