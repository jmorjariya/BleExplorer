package com.example.bleexplorer.ui.components

import android.os.Build
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.plus
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** Space between the edge of a scrolling screen and its content. */
private val ScreenMargin = 16.dp

/** Blur of the content behind a bar. */
private val BlurRadius = 20.dp

/** Lower part of the bar that fades out, in place of a dividing line. */
private val FadeHeight = 12.dp

/** Opacity of the bar. High enough for its text to stay readable on any content. */
private const val BLURRED_BAR_ALPHA = 0.8f

/** The same without blur, where sharp content behind the text would be distracting. */
private const val PLAIN_BAR_ALPHA = 0.95f

/** Blurring needs Android 12. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Room around scrolling content that may pass under the title bar.
 *
 * @param bars space taken up by bars.
 * @return that space plus the usual margin.
 */
fun screenPadding(bars: PaddingValues): PaddingValues = bars + PaddingValues(ScreenMargin)

/**
 * Draws content as usual and keeps a copy for [backdrop].
 *
 * @param copy where to keep it.
 * @param background colour behind the content.
 * @return the modifier.
 */
internal fun Modifier.copyTo(copy: GraphicsLayer, background: Color): Modifier = drawWithContent {
    copy.record {
        drawRect(background)
        this@drawWithContent.drawContent()
    }
    drawLayer(copy)
}

/**
 * Translucent background for a bar at the top of the screen, blurring what is behind it.
 *
 * @param content copy of the screen, made with [copyTo]. It must start at the same corner.
 * @param color colour of the bar.
 * @return the modifier.
 */
internal fun Modifier.backdrop(content: GraphicsLayer, color: Color): Modifier = drawWithCache {
    val bar = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
    val fade = Brush.verticalGradient(
        listOf(Color.Black, Color.Transparent),
        startY = size.height - FadeHeight.toPx(),
        endY = size.height,
    )
    val blurred = obtainGraphicsLayer().apply {
        if (canBlur) {
            renderEffect = BlurEffect(BlurRadius.toPx(), BlurRadius.toPx(), TileMode.Clamp)
        }
        record(size = bar) { drawLayer(content) }
    }
    // Faded after blurring, because the blur would spread the edge over the content below.
    val glass = obtainGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
        record(size = bar) {
            drawLayer(blurred)
            drawRect(color, alpha = if (canBlur) BLURRED_BAR_ALPHA else PLAIN_BAR_ALPHA)
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    }
    onDrawBehind { drawLayer(glass) }
}
