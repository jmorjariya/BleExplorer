package com.example.bleexplorer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot
import androidx.core.splashscreen.R as SplashR

/** Launcher and splash artwork must survive the masks Android applies and stay legible. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppIconTest {

    private val context = ContextThemeWrapper(
        ApplicationProvider.getApplicationContext<Context>(),
        R.style.Theme_BleExplorer_Starting,
    )

    /** Verifies: launcher foreground is not cropped by any launcher icon shape. */
    @Test
    fun launcherForegroundStaysInsideSafeZone() {
        assertFitsInCircle(render(R.drawable.ic_launcher_foreground), LAUNCHER_SAFE_ZONE_RADIUS)
    }

    /** Verifies: splash icon is not cropped by the circular splash mask. */
    @Test
    fun splashIconStaysInsideSplashMask() {
        assertFitsInCircle(render(splashIcon()), SPLASH_MASK_RADIUS)
    }

    /** Verifies: launcher rune and signal arcs stand out from the gradient behind them. */
    @Test
    fun launcherIconStandsOutFromItsBackground() {
        val foreground = render(R.drawable.ic_launcher_foreground)
        val background = render(R.drawable.ic_launcher_background)

        assertContrast("rune", foreground.colorAt(RUNE_X), background.colorAt(RUNE_X))
        assertContrast("signal arc", foreground.colorAt(LAUNCHER_ARC_X), background.colorAt(LAUNCHER_ARC_X))
    }

    /** Verifies: splash badge, rune and signal arcs stand out from what is behind them. */
    @Test
    fun splashIconStandsOutFromSplashBackground() {
        val icon = render(splashIcon())
        val background = themeValue(SplashR.attr.windowSplashScreenBackground).data

        assertContrast("badge", icon.colorAt(BADGE_X), background)
        assertContrast("rune", icon.colorAt(RUNE_X), icon.colorAt(BADGE_X))
        assertContrast("signal arc", icon.colorAt(SPLASH_ARC_X), background)
    }

    private fun splashIcon(): Int = themeValue(SplashR.attr.windowSplashScreenAnimatedIcon).resourceId

    private fun themeValue(@AttrRes attribute: Int): TypedValue = TypedValue().also {
        assertTrue("splash theme attribute is not set", context.theme.resolveAttribute(attribute, it, true))
    }

    private fun render(@DrawableRes drawable: Int): Bitmap =
        requireNotNull(ContextCompat.getDrawable(context, drawable)).toBitmap(BITMAP_SIZE, BITMAP_SIZE)

    /** Colour on the horizontal centre line at [x], given in icon units. */
    private fun Bitmap.colorAt(x: Int): Int = this[x * PIXELS_PER_UNIT, height / 2]

    private fun assertFitsInCircle(icon: Bitmap, maxRadius: Float) {
        val radius = artworkRadius(icon)
        assertTrue("artwork radius $radius exceeds $maxRadius", radius <= maxRadius)
        assertTrue("artwork radius $radius is too small to read", radius >= maxRadius / 2)
    }

    /** Distance in icon units from the centre to the farthest visible pixel. */
    private fun artworkRadius(icon: Bitmap): Float {
        val centre = (BITMAP_SIZE - 1) / 2f
        val visibleDistances = (0 until BITMAP_SIZE * BITMAP_SIZE).asSequence()
            .map { it % BITMAP_SIZE to it / BITMAP_SIZE }
            .filter { (x, y) -> Color.alpha(icon[x, y]) > ANTIALIASING_ALPHA }
            .map { (x, y) -> hypot(x - centre, y - centre) }
        return (visibleDistances.maxOrNull() ?: 0f) / PIXELS_PER_UNIT
    }

    private fun assertContrast(part: String, color: Int, background: Int) {
        val contrast = ColorUtils.calculateContrast(color, background)
        assertTrue("$part contrast is only $contrast", contrast >= MIN_GRAPHIC_CONTRAST)
    }

    private companion object {
        /** Both icons are drawn on a 108-unit canvas. */
        const val PIXELS_PER_UNIT = 4
        const val BITMAP_SIZE = 108 * PIXELS_PER_UNIT

        /** Adaptive icons guarantee only the central 66 units are visible. */
        const val LAUNCHER_SAFE_ZONE_RADIUS = 33f

        /** The splash screen shows a circle two thirds of the canvas wide. */
        const val SPLASH_MASK_RADIUS = 36f

        /** Points on the centre line: the rune, the badge left of it, and the right (inner) arc. */
        const val RUNE_X = 54
        const val BADGE_X = 40
        const val LAUNCHER_ARC_X = 80
        const val SPLASH_ARC_X = 81

        /** WCAG 2.1 minimum contrast for graphics. */
        const val MIN_GRAPHIC_CONTRAST = 3.0
        const val ANTIALIASING_ALPHA = 16
    }
}
