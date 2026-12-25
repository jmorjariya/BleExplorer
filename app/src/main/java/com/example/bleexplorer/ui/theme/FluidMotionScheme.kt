package com.example.bleexplorer.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.MotionScheme
import kotlin.math.PI

/** Response of movement and size changes, in seconds. */
private const val SPATIAL_RESPONSE = 0.4f
private const val FAST_SPATIAL_RESPONSE = 0.3f
private const val SLOW_SPATIAL_RESPONSE = 0.5f

/** Response of colour and opacity changes, in seconds. */
private const val EFFECTS_RESPONSE = 0.3f
private const val FAST_EFFECTS_RESPONSE = 0.2f
private const val SLOW_EFFECTS_RESPONSE = 0.4f

/**
 * Motion scheme of springs that settle without overshooting.
 *
 * Nothing in the app is thrown or flicked into place, so a bounce would have no cause. Springs
 * can still be redirected midway, and carry on from their current position and speed.
 */
internal object FluidMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = settle(SPATIAL_RESPONSE)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = settle(FAST_SPATIAL_RESPONSE)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = settle(SLOW_SPATIAL_RESPONSE)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = settle(EFFECTS_RESPONSE)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = settle(FAST_EFFECTS_RESPONSE)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = settle(SLOW_EFFECTS_RESPONSE)
}

/**
 * Critically damped spring.
 *
 * @param response how quickly it follows its target, in seconds. Lower is snappier.
 * @return the spring.
 */
private fun <T> settle(response: Float): FiniteAnimationSpec<T> {
    val frequency = 2 * PI.toFloat() / response
    return spring(Spring.DampingRatioNoBouncy, stiffness = frequency * frequency)
}
