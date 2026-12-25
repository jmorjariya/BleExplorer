package com.example.bleexplorer.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** How RSSI is turned into words and gauge positions, and how the gauge shows them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignalStrengthTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: the rating gets better with the signal. */
    @Test
    fun signalIsRatedFromVeryWeakToExcellent() {
        val ratings = listOf(-95, -85, -75, -60, -45).map { signalQuality(rssiToLevel(it)) }
        assertEquals(listOf("Very weak", "Weak", "Fair", "Good", "Excellent"), ratings)
    }

    /** Verifies: the gauge spans the usual range and does not overshoot outside it. */
    @Test
    fun gaugeSpansTheUsualRange() {
        val positions = listOf(-120, -100, -70, -40, 10).map(::signalFraction)
        assertEquals(listOf(0f, 0f, 0.5f, 1f, 1f), positions)
    }

    /** Verifies: value and rating do not run into the ring at Android's largest font size. */
    @Test
    fun textStaysInsideTheRingWithLargeText() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                BleExplorerTheme(reduceMotion = true) { SignalGauge(rssi = -45) }
            }
        }
        val gauge = compose.onNodeWithContentDescription("Signal Excellent, -45 dBm").fetchSemanticsNode().boundsInRoot
        val texts = listOf("-45", "dBm", "Excellent").map {
            compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }

        val reach = texts.flatMap { it.corners() }.maxOf { (it - gauge.center).getDistance() }

        assertTrue("text reaches $reach px, gauge is ${gauge.width} px wide", reach < gauge.width / 2 - RING_WIDTH)
    }

    /** The four corners. */
    private fun Rect.corners() = listOf(topLeft, topRight, bottomLeft, bottomRight)

    private companion object {
        const val RING_WIDTH = 11f
    }
}
