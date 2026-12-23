package com.example.bleexplorer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalReducedMotion

/**
 * Radar-style scanning indicator: three expanding pulse rings plus a rotating sweep.
 *
 * The animation runs on the render thread via [rememberInfiniteTransition] and only
 * invalidates the [Canvas] draw phase, so it never triggers recomposition of the device list
 * and cannot interfere with BLE work. With reduced motion enabled a static icon is shown.
 *
 * @param isScanning animate only while a scan is running.
 * @param modifier layout modifier.
 * @param size diameter of the radar.
 */
@Composable
fun ScanningAnimation(isScanning: Boolean, modifier: Modifier = Modifier, size: Dp = 120.dp) {
    val color = MaterialTheme.colorScheme.primary
    val description = if (isScanning) "Scanning for devices" else "Not scanning"
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (isScanning && !LocalReducedMotion.current) {
            RadarCanvas(color, Modifier.size(size))
        }
        Icon(
            imageVector = if (isScanning) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Filled.Bluetooth,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(size / 3),
        )
    }
}

/**
 * Draws the animated rings and sweep.
 *
 * @param color base colour for rings and sweep.
 * @param modifier size modifier.
 */
@Composable
private fun RadarCanvas(color: Color, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_000, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse",
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    Canvas(modifier) {
        val maxRadius = size.minDimension / 2
        repeat(3) { ring ->
            val progress = (pulse + ring / 3f) % 1f
            drawCircle(
                color = color.copy(alpha = (1f - progress) * 0.6f),
                radius = maxRadius * progress,
                style = Stroke(width = 3.dp.toPx()),
            )
        }
        rotate(sweep) {
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, color.copy(alpha = 0.35f)),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = true,
                topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                size = androidx.compose.ui.geometry.Size(maxRadius * 2, maxRadius * 2),
            )
        }
    }
}
