package com.example.bleexplorer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Choosing one of a few options with connected buttons. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChoiceRowTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: tapping an option selects it, and screen readers hear a group of radio buttons. */
    @Test
    fun behavesLikeAGroupOfRadioButtons() {
        show(width = 320)
        option("Balanced").assertIsOff()

        option("Balanced").performClick()

        option("Balanced").assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
    }

    /** Verifies: options share one line, with equal and comfortably large buttons. */
    @Test
    fun optionsShareOneLine() {
        show(width = 320)

        val bounds = options.map { option(it).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot() }

        assertEquals(1, bounds.map { it.top }.distinct().size)
        assertEquals(1, bounds.map { it.bottom }.distinct().size)
    }

    /** Verifies: options move below each other when a word would not fit. */
    @Test
    fun optionsAreStackedWhereAWordDoesNotFit() {
        show(width = 150)

        val bounds = options.map { option(it).getUnclippedBoundsInRoot() }

        assertTrue(bounds.zipWithNext().all { (above, below) -> below.top >= above.bottom })
    }

    /** Verifies: stacked buttons are as round on the left as on the right. */
    @Test
    fun stackedButtonsAreSymmetrical() {
        show(width = 150)

        val group = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        val pixels = group.captureToImage().toPixelMap()

        val asymmetrical = (0 until pixels.height).filter { y ->
            val right = pixels[pixels.width - 1 - CORNER_INSET, y]
            abs(pixels[CORNER_INSET, y].red - right.red) > SMOOTHING
        }
        assertEquals("rows of pixels that differ", emptyList<Int>(), asymmetrical)
    }

    private val options = listOf("Low power", "Balanced", "Low latency")

    /** The option with the given label. */
    private fun option(label: String): SemanticsNodeInteraction = compose.onNodeWithText(label)

    /** Shows a row of options in the given width. */
    private fun show(width: Int) {
        var selected by mutableStateOf(options.first())
        compose.setContent {
            BleExplorerTheme(reduceMotion = true) {
                Box(Modifier.width(width.dp)) {
                    ChoiceRow(options, selected, { it }) { selected = it }
                }
            }
        }
    }

    private companion object {
        /** Close enough to the edge to be inside a rounded corner. */
        const val CORNER_INSET = 2

        /** Smoothed edges may differ a little, but far less than a button from its background. */
        const val SMOOTHING = 0.05f
    }
}
