package com.example.bleexplorer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.local.ThemeMode
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The title bar is a translucent layer that content scrolls under. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class AppScaffoldTest {

    @get:Rule
    val compose = createComposeRule()

    private var surface = Color.Unspecified

    /** Verifies: before scrolling, the bar looks like the rest of the screen. */
    @Test
    fun barBlendsInAtTheTop() {
        show(scrolledBy = 0)

        assertClose(surface, barPixel())
    }

    /** Verifies: scrolled content shines through, but faintly enough to keep the title readable. */
    @Test
    fun scrolledContentShinesThrough() {
        show(scrolledBy = 200)

        val pixel = barPixel()
        assertTrue("$pixel has no red in it", pixel.red - pixel.green > MIN_TINT)
        assertTrue("$pixel is too far from $surface", surface.green - pixel.green < MAX_TINT)
    }

    /** Verifies: content resting at the usual margin below the bar is not hazed by it. */
    @Test
    fun contentBelowTheBarIsClear() {
        show(scrolledBy = 200)

        assertClose(Color.Red, pixelAt(BAR_HEIGHT + MARGIN))
    }

    /** Colour of the bar where neither the title nor a button is. */
    private fun barPixel(): Color = pixelAt(BAR_HEIGHT / 2)

    /** Colour near the end of the screen at the given height. */
    private fun pixelAt(y: Int): Color =
        compose.onRoot().captureToImage().toPixelMap().let { it[it.width - 20, y] }

    /** Same colour, apart from rounding. */
    private fun assertClose(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, ROUNDING)
        assertEquals(expected.green, actual.green, ROUNDING)
        assertEquals(expected.blue, actual.blue, ROUNDING)
    }

    /** A red block under the bar, scrolled by some pixels. */
    private fun show(scrolledBy: Int) {
        val listState = LazyListState(0, scrolledBy)
        compose.setContent {
            BleExplorerTheme(themeMode = ThemeMode.LIGHT, reduceMotion = true) {
                surface = MaterialTheme.colorScheme.background
                AppScaffold(title = { Text("Title") }, scrollState = listState) { padding ->
                    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = padding) {
                        item { Box(Modifier.fillMaxWidth().height(2_000.dp).background(Color.Red)) }
                    }
                }
            }
        }
    }

    private companion object {
        const val BAR_HEIGHT = 64
        const val MARGIN = 16
        const val ROUNDING = 0.01f
        const val MIN_TINT = 0.05f
        const val MAX_TINT = 0.25f
    }
}
