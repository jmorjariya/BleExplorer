package com.example.bleexplorer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.rememberLoop
import kotlin.math.cos
import kotlin.math.sin

/** Time the sweep takes to turn once. */
private const val SWEEP_TURN_MILLIS = 2_600

/** Width of the sweep as a share of a full turn. */
internal const val SWEEP_WIDTH = 0.28f

/** Rings of the radar grid. */
private const val RING_COUNT = 3

/** Strongest signals shown as blips; more would overlap at this size. */
private const val MAX_BLIPS = 16

/** Turn between consecutive hashes that spreads blips evenly instead of clustering them. */
private const val GOLDEN_ANGLE = 137.508

/** Blips stay between the icon in the middle and the outer ring. */
private const val NEAREST_BLIP = 0.4f
private const val FARTHEST_BLIP = 0.94f

/** Brightness of a blip just before the sweep reaches it again. */
private const val DIMMEST_BLIP = 0.35f
private val BlipRadius = 3.dp

/**
 * A device plotted on the radar.
 *
 * @property id stable identity, so a blip keeps its place while its signal changes.
 * @property angle direction in degrees. BLE has no bearing, so it is derived from [id].
 * @property distance 0 at the centre to 1 at the edge; stronger signals are closer.
 */
@Immutable
data class RadarBlip(val id: String, val angle: Float, val distance: Float)

/**
 * Plots the strongest devices.
 *
 * @param devices scan results.
 * @return at most [MAX_BLIPS] blips.
 */
fun radarBlips(devices: List<BleDevice>): List<RadarBlip> = devices
    .sortedByDescending { it.rssi }
    .take(MAX_BLIPS)
    .map { device ->
        RadarBlip(
            id = device.address,
            angle = (device.address.hashCode() * GOLDEN_ANGLE).mod(360.0).toFloat(),
            distance = FARTHEST_BLIP - (FARTHEST_BLIP - NEAREST_BLIP) * signalFraction(device.rssi),
        )
    }

/**
 * Brightness of a blip: full as the sweep passes it, then fading until the next pass.
 *
 * @param angle direction of the blip in degrees.
 * @param sweepProgress progress of the current turn, 0 to 1.
 * @return brightness from 0 to 1.
 */
fun blipGlow(angle: Float, sweepProgress: Float): Float {
    val leadingEdge = (sweepProgress + SWEEP_WIDTH) * 360f
    return 1f - (leadingEdge - angle).mod(360f) / 360f
}

/**
 * Radar with a rotating sweep and one blip per nearby device. Decoration: put the state of the
 * scan into words next to it.
 *
 * The sweep only redraws and never recomposes, so it cannot slow down the device list. With
 * reduced motion the grid and blips stay but nothing moves.
 *
 * @param isScanning turn the sweep only while a scan is running.
 * @param modifier layout modifier.
 * @param size diameter of the radar.
 * @param blips devices to plot, see [radarBlips].
 * @param color grid, sweep and icon colour.
 * @param accent blip colour.
 */
@Composable
fun ScanningAnimation(
    isScanning: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    blips: List<RadarBlip> = emptyList(),
    color: Color = MaterialTheme.colorScheme.primary,
    accent: Color = MaterialTheme.colorScheme.tertiary,
) {
    val sweep = rememberLoop(isScanning, SWEEP_TURN_MILLIS)
        .takeIf { isScanning && !LocalReducedMotion.current }
    Box(
        modifier = modifier
            .size(size)
            .drawBehind { drawGrid(color) }
            .then(if (sweep != null) Modifier.radarSweep(color, sweep) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        blips.forEach { blip -> key(blip.id) { Blip(blip, sweep, accent) } }
        Icon(
            Icons.Filled.Bluetooth,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(size / 4),
        )
    }
}

/** Faint disc with evenly spaced rings. */
private fun DrawScope.drawGrid(color: Color) {
    val stroke = Stroke(1.dp.toPx())
    val maxRadius = (size.minDimension - stroke.width) / 2
    drawCircle(color.copy(alpha = 0.08f), maxRadius)
    (1..RING_COUNT).forEach { ring ->
        drawCircle(color.copy(alpha = 0.3f), maxRadius * ring / RING_COUNT, style = stroke)
    }
}

/** Rotating beam that fades out behind its leading edge. */
private fun Modifier.radarSweep(color: Color, progress: State<Float>): Modifier = drawWithCache {
    // Ends transparent as well, or the bright colour would bleed into the trailing edge.
    val beam = Brush.sweepGradient(
        0f to Color.Transparent,
        SWEEP_WIDTH to color.copy(alpha = 0.5f),
        1f to Color.Transparent,
    )
    onDrawBehind {
        rotate(progress.value * 360f) {
            drawArc(beam, startAngle = 0f, sweepAngle = SWEEP_WIDTH * 360f, useCenter = true)
        }
    }
}

/** One device: pops in, glides when its signal changes and lights up as the sweep passes. */
@Composable
private fun BoxScope.Blip(blip: RadarBlip, sweep: State<Float>?, color: Color) {
    val motion = MaterialTheme.motionScheme
    val distance =
        animateFloatAsState(blip.distance, motion.slowSpatialSpec(), label = "blipDistance")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, motion.defaultSpatialSpec()) }
    Spacer(
        Modifier
            .matchParentSize()
            .drawBehind {
                val glow = sweep?.let { blipGlow(blip.angle, it.value) } ?: 1f
                val radians = Math.toRadians(blip.angle.toDouble())
                val reach = size.minDimension / 2 * distance.value
                val position = center +
                        Offset(cos(radians).toFloat() * reach, sin(radians).toFloat() * reach)
                val radius = BlipRadius.toPx() * appear.value
                drawCircle(color.copy(alpha = 0.3f * glow), radius * 2f, position)
                drawCircle(
                    color.copy(alpha = DIMMEST_BLIP + (1f - DIMMEST_BLIP) * glow),
                    radius,
                    position,
                )
            },
    )
}
