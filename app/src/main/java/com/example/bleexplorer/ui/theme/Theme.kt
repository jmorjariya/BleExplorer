package com.example.bleexplorer.ui.theme

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.example.bleexplorer.data.local.ThemeMode

/**
 * `true` when decorative animations should be skipped.
 *
 * Provided by [BleExplorerTheme] from the user's "Reduce motion" setting combined with the
 * system "Remove animations" accessibility option (animator duration scale of 0).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Strength of the tint on a selected card. */
private const val SELECTED_TINT = 0.35f

/** `true` when the active colour scheme is dark. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** Connection and signal state colours for the active theme. */
val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

/**
 * Colours of the gradient "hero" cards.
 *
 * @property gradient background colours, start to end.
 * @property content text and icon colour, readable on the whole gradient.
 * @property accent warm highlight for small graphics.
 */
@Immutable
data class HeroColors(val gradient: List<Color>, val content: Color, val accent: Color) {
    /** Diagonal background brush. */
    val brush: Brush get() = Brush.linearGradient(gradient)
}

/**
 * Picks hero colours from a colour scheme, so they also suit wallpaper colours.
 *
 * @param scheme active colour scheme.
 * @param dark whether [scheme] is dark.
 * @return the colours.
 */
internal fun heroColors(scheme: ColorScheme, dark: Boolean): HeroColors = if (dark) {
    HeroColors(
        listOf(scheme.primaryContainer, scheme.secondaryContainer),
        scheme.onPrimaryContainer,
        scheme.tertiary
    )
} else {
    HeroColors(
        listOf(scheme.primary, scheme.secondary),
        scheme.onPrimary,
        scheme.tertiaryContainer
    )
}

/**
 * Hero colours for the active theme.
 *
 * @return the colours.
 */
@Composable
fun heroColors(): HeroColors {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    return remember(scheme, dark) { heroColors(scheme, dark) }
}

/**
 * Card background that stands out from the screen background in both themes.
 *
 * @param dark whether this scheme is dark.
 * @return the colour.
 */
internal fun ColorScheme.card(dark: Boolean): Color =
    if (dark) surfaceContainer else surfaceContainerLowest

/**
 * [card] tinted to mark the open item, but lightly enough for tags to stand out on it.
 *
 * @param dark whether this scheme is dark.
 * @return the colour.
 */
internal fun ColorScheme.selectedCard(dark: Boolean): Color =
    lerp(card(dark), secondaryContainer, SELECTED_TINT)

/**
 * Background for a group inside a [card].
 *
 * @param dark whether this scheme is dark.
 * @return the colour.
 */
internal fun ColorScheme.inset(dark: Boolean): Color =
    if (dark) surfaceContainerHigh else surfaceContainerLow

/**
 * Resolves the user's choice against the system setting.
 *
 * @return `true` when the dark theme is shown.
 */
@Composable
@ReadOnlyComposable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Application theme.
 *
 * Chooses light/dark from [themeMode], uses the brand palette unless [dynamicColor] is enabled
 * on Android 12+, and publishes [LocalReducedMotion], [LocalIsDarkTheme] and
 * [LocalStatusColors].
 *
 * @param themeMode SYSTEM follows the device setting.
 * @param dynamicColor use wallpaper-based colours where supported.
 * @param reduceMotion user preference to minimise animation.
 * @param content themed content.
 */
@Composable
fun BleExplorerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = themeMode.isDark()
    val context = LocalContext.current
    val reduced = reduceMotion || remember(context) { context.areAnimationsRemoved() }
    CompositionLocalProvider(
        LocalReducedMotion provides reduced,
        LocalIsDarkTheme provides dark,
        LocalStatusColors provides if (dark) DarkStatusColors else LightStatusColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme(context, dark, dynamicColor),
            motionScheme = if (reduced) InstantMotionScheme else MotionScheme.expressive(),
            shapes = BleShapes,
            typography = BleTypography,
            content = content,
        )
    }
}

/** Wallpaper colours when requested and supported, otherwise the brand palette. */
private fun colorScheme(context: Context, dark: Boolean, dynamicColor: Boolean): ColorScheme =
    when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> DarkColors
        else -> LightColors
    }

/** `true` when the system "Remove animations" accessibility option is on. */
private fun Context.areAnimationsRemoved(): Boolean = runCatching {
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)
