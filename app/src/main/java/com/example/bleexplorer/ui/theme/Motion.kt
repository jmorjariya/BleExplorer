package com.example.bleexplorer.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Size of a pressed card relative to its normal size. */
private const val PRESSED_SCALE = 0.97f

/**
 * Motion scheme that jumps straight to the end state.
 *
 * [BleExplorerTheme] installs it when motion is reduced. Everything that takes its animation
 * spec from `MaterialTheme.motionScheme`, including Material's own components, then becomes
 * instant without checking [LocalReducedMotion] itself.
 */
internal object InstantMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Enter transition for content that pushes its neighbours aside, such as banners and card bodies.
 *
 * @return the transition.
 */
@Composable
fun revealEnter(): EnterTransition = MaterialTheme.motionScheme.let { motion ->
    expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec())
}

/**
 * Exit transition matching [revealEnter].
 *
 * @return the transition.
 */
@Composable
fun revealExit(): ExitTransition = MaterialTheme.motionScheme.let { motion ->
    shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
}

/**
 * Fades a list item in and out, and lets it glide to its new place when the list changes.
 *
 * @return the modifier.
 */
// Only an item of a lazy list can animate its placement, so that scope has to be the receiver.
@Suppress("ModifierFactoryExtensionFunction")
@Composable
fun LazyItemScope.animatedItem(): Modifier = MaterialTheme.motionScheme.let { motion ->
    Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

/**
 * Shrinks content slightly while it is pressed. Does nothing when motion is reduced.
 *
 * @param interactions interaction source of the clickable content.
 * @return the modifier.
 */
@Composable
fun Modifier.pressScale(interactions: InteractionSource): Modifier {
    if (LocalReducedMotion.current) return this
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Endless progress from 0 to 1 for decorative loops such as the radar sweep.
 *
 * Read the value in a draw or `graphicsLayer` block: the loop then only redraws and never
 * recomposes. The value stays at 0 while [running] is `false` or motion is reduced.
 *
 * @param running whether the loop should move.
 * @param durationMillis length of one pass.
 * @param repeatMode restart from 0, or run back and forth.
 * @return the progress.
 */
@Composable
fun rememberLoop(
    running: Boolean,
    durationMillis: Int,
    repeatMode: RepeatMode = RepeatMode.Restart,
): State<Float> {
    if (!running || LocalReducedMotion.current) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "loop").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis, easing = LinearEasing), repeatMode),
        label = "loopProgress",
    )
}
