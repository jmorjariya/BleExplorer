package com.example.bleexplorer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.rememberLoop

/** Duration of one full shimmer sweep. */
private const val SHIMMER_MILLIS = 1_300

/** Width of the moving highlight. */
private val ShimmerBand = 160.dp

/** Distance the highlight travels at least, so that it moves at the same speed in all shapes. */
private val ShimmerTravel = 420.dp

/** Number of placeholder cards shown while waiting for the first scan results. */
private const val PLACEHOLDER_COUNT = 5

/** How much fainter each card is than the one above it. */
private const val FADE_PER_CARD = 0.17f

/**
 * Fills a shape with a muted colour and a highlight that sweeps across it. Only redraws.
 *
 * @param shape placeholder outline.
 * @param progress position of the highlight, shared by all shapes.
 * @return the modifier.
 */
@Composable
private fun Modifier.shimmer(shape: Shape, progress: State<Float>): Modifier {
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    val highlight = MaterialTheme.colorScheme.primaryContainer
    return clip(shape).drawWithCache {
        val band = ShimmerBand.toPx()
        val travel = maxOf(ShimmerTravel.toPx(), size.width) + band
        val brush = Brush.horizontalGradient(listOf(base, highlight, base), startX = 0f, endX = band)
        onDrawBehind {
            val left = travel * progress.value - band
            translate(left) { drawRect(brush, topLeft = Offset(-left, 0f), size = size) }
        }
    }
}

/**
 * Placeholder with the same layout as a [BleDeviceCard], so results replace it without a jump.
 *
 * @param progress position of the highlight.
 * @param modifier layout modifier.
 */
@Composable
private fun ShimmerDeviceCard(progress: State<Float>, modifier: Modifier = Modifier) {
    val line = MaterialTheme.shapes.extraSmall
    AppCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(44.dp).shimmer(CircleShape, progress))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.fillMaxWidth(0.7f).height(16.dp).shimmer(line, progress))
                    Spacer(Modifier.fillMaxWidth(0.5f).height(12.dp).shimmer(line, progress))
                }
                Spacer(Modifier.width(26.dp).height(18.dp).shimmer(line, progress))
            }
            Spacer(Modifier.align(Alignment.End).width(108.dp).height(36.dp).shimmer(CircleShape, progress))
        }
    }
}

/**
 * Placeholder cards shown while a scan is running but nothing has been discovered yet. They
 * fade towards the bottom to suggest a list that is still filling, and keep still when motion is
 * reduced.
 *
 * @param modifier layout modifier.
 */
@Composable
fun ShimmerDeviceList(modifier: Modifier = Modifier) {
    val progress = rememberLoop(running = true, SHIMMER_MILLIS)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("shimmerList"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(PLACEHOLDER_COUNT) { index ->
            ShimmerDeviceCard(progress, Modifier.graphicsLayer { alpha = 1f - index * FADE_PER_CARD })
        }
    }
}
