package com.example.bleexplorer.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Motion settles without bouncing, and headings are set tighter than running text. */
@RunWith(AndroidJUnit4::class)
class FluidMotionTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: every spec is a spring, so it can be redirected midway, and none overshoots. */
    @Test
    fun springsDoNotOvershoot() {
        var specs = emptyList<Any>()
        compose.setContent {
            BleExplorerTheme {
                specs = with(MaterialTheme.motionScheme) {
                    listOf(
                        defaultSpatialSpec<Float>(),
                        fastSpatialSpec<Float>(),
                        slowSpatialSpec<Float>(),
                        defaultEffectsSpec<Float>(),
                        fastEffectsSpec<Float>(),
                        slowEffectsSpec<Float>(),
                    )
                }
            }
        }
        compose.waitForIdle()

        val damping = specs.map { (it as SpringSpec<*>).dampingRatio }
        assertEquals(List(specs.size) { Spring.DampingRatioNoBouncy }, damping)
    }

    /** Verifies: the larger a heading, the tighter its letters. */
    @Test
    fun trackingTightensWithSize() {
        val tracking = headings(BleTypography).map { it.letterSpacing.value }

        assertTrue("$tracking", tracking.all { it < 0f })
        assertEquals(tracking.sorted(), tracking)
    }

    /** Verifies: the larger a heading, the smaller its line height relative to the text. */
    @Test
    fun leadingTightensWithSize() {
        val leading = headings(BleTypography).map { it.lineHeight.value / it.fontSize.value }

        assertEquals(leading.sorted(), leading)
    }

    /** Headings from largest to smallest. */
    private fun headings(type: Typography): List<TextStyle> =
        listOf(type.headlineMedium, type.headlineSmall, type.titleLarge)
}
