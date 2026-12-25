package com.example.bleexplorer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.repeatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalReducedMotion

/** Time the illustration takes to float up, and again to float down. */
private const val FLOAT_MILLIS = 1_900

/** The illustration then rests, so that a screen left open can stop drawing. */
private const val FLOAT_COUNT = 4
private val FloatHeight = 6.dp

/** Rises from 0 to 1 and falls back, [FLOAT_COUNT] times. */
private val floatSpec = repeatable<Float>(
    FLOAT_COUNT,
    keyframes {
        durationMillis = FLOAT_MILLIS * 2
        0f at 0 using FastOutSlowInEasing
        1f at FLOAT_MILLIS using FastOutSlowInEasing
    },
)

/**
 * Centred illustration, title, explanation and optional action for empty screens.
 *
 * The icon floats gently inside a breathing halo for a while. Both only redraw, without
 * recomposition.
 * Content width is capped so text stays readable on tablets.
 *
 * @param icon illustration.
 * @param title short headline.
 * @param message explanation of the state and what to do next.
 * @param modifier layout modifier.
 * @param action optional call-to-action (e.g. a button).
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .widthIn(max = 420.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FloatingIcon(icon)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.invoke()
    }
}

/**
 * Centres an [EmptyState] on the whole screen, and lets it scroll where it does not fit, such as
 * in landscape with large text.
 *
 * @param modifier layout modifier.
 * @param content what to centre.
 */
@Composable
fun CenteredScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Icon on two soft discs; the outer one breathes while the icon floats. */
@Composable
private fun FloatingIcon(icon: ImageVector) {
    val float = remember { Animatable(0f) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(reduced) {
        if (reduced) float.snapTo(0f) else float.animateTo(0f, floatSpec)
    }
    val halo = MaterialTheme.colorScheme.primaryContainer
    Box(
        Modifier
            .size(112.dp)
            .drawBehind {
                val radius = size.minDimension / 2
                drawCircle(halo.copy(alpha = 0.4f), radius * (0.86f + 0.14f * float.value))
                drawCircle(halo, radius * 0.64f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer { translationY = -FloatHeight.toPx() * float.value },
        )
    }
}
