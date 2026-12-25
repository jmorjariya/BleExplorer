package com.example.bleexplorer.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The highlight that sweeps over the placeholders. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShimmerPlaceholderTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: the sweep only changes colours and never hides a part of a placeholder. */
    @Test
    fun placeholdersStayCompleteDuringTheSweep() {
        compose.mainClock.autoAdvance = false
        compose.setContent { BleExplorerTheme { ShimmerDeviceList() } }

        val areas = List(SAMPLES) {
            compose.mainClock.advanceTimeBy(SAMPLE_INTERVAL_MILLIS)
            paintedArea()
        }

        assertTrue("painted pixels: $areas", areas.min() > areas.max() * ALMOST_ALL)
    }

    /** Number of pixels in the first card that belong to a placeholder or the card's outline. */
    private fun paintedArea(): Int {
        val pixels = compose.onNodeWithTag("shimmerList").captureToImage().toPixelMap()
        return (0 until FIRST_CARD_HEIGHT).sumOf { y ->
            (0 until pixels.width).count { x -> pixels[x, y] != Color.White }
        }
    }

    private companion object {
        /** Together a little more than one whole sweep. */
        const val SAMPLES = 14
        const val SAMPLE_INTERVAL_MILLIS = 100L
        const val FIRST_CARD_HEIGHT = 100

        /** Leaves room for rounding at the smoothed edges. */
        const val ALMOST_ALL = 0.99f
    }
}
