package com.example.bleexplorer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalReducedMotion

/** Duration of one full shimmer sweep, in milliseconds. */
private const val SHIMMER_DURATION_MILLIS = 1_200

/** Width of the moving highlight band, in pixels. */
private const val SHIMMER_BAND_WIDTH = 350f

/** Number of skeleton cards shown while waiting for the first scan results. */
private const val SHIMMER_PLACEHOLDER_COUNT = 5

/**
 * An animated brush that sweeps a bright band across a muted base, used to give skeleton
 * placeholders the "shimmer" loading effect. The animation runs on the render thread via
 * [rememberInfiniteTransition] and only invalidates the draw phase, so it never recomposes the
 * device list. With reduced motion enabled a static gradient is returned instead.
 *
 * @return the brush to paint skeleton shapes with.
 */
@Composable
private fun rememberShimmerBrush(): Brush {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val colors = listOf(base, highlight, base)
    if (LocalReducedMotion.current) {
        return Brush.horizontalGradient(colors)
    }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = -SHIMMER_BAND_WIDTH,
        targetValue = SHIMMER_BAND_WIDTH * 2,
        animationSpec = infiniteRepeatable(
            tween(SHIMMER_DURATION_MILLIS, easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "offset",
    )
    return Brush.linearGradient(
        colors = colors,
        start = Offset(offset, 0f),
        end = Offset(offset + SHIMMER_BAND_WIDTH, 0f),
    )
}

/**
 * A single skeleton card mimicking a [BleDeviceCard]: a round avatar block and two text lines.
 *
 * @param brush shimmer brush shared across placeholders so they animate in sync.
 * @param modifier layout modifier.
 */
@Composable
fun ShimmerDeviceCard(brush: Brush, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.4f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush),
                )
            }
        }
    }
}

/**
 * A column of shimmering skeleton cards shown while a scan is running but no devices have been
 * discovered yet, giving immediate feedback that work is in progress.
 *
 * @param modifier layout modifier.
 * @param count number of skeleton cards to show.
 */
@Composable
fun ShimmerDeviceList(modifier: Modifier = Modifier, count: Int = SHIMMER_PLACEHOLDER_COUNT) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("shimmerList"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(count) { ShimmerDeviceCard(brush) }
    }
}
