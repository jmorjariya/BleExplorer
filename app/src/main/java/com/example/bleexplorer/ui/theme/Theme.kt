package com.example.bleexplorer.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.bleexplorer.data.local.ThemeMode

private val LightColors = lightColorScheme(
    primary = BluePrimaryLight,
    onPrimary = BlueOnPrimaryLight,
    primaryContainer = BluePrimaryContainerLight,
    onPrimaryContainer = BlueOnPrimaryContainerLight,
    secondary = TealSecondaryLight,
    secondaryContainer = TealSecondaryContainerLight,
    onSecondaryContainer = TealOnSecondaryContainerLight,
    tertiary = VioletTertiaryLight,
    tertiaryContainer = VioletTertiaryContainerLight,
    surface = SurfaceLight,
    surfaceContainer = SurfaceContainerLight,
    onSurface = OnSurfaceLight,
    error = ErrorLight,
)

private val DarkColors = darkColorScheme(
    primary = BluePrimaryDark,
    onPrimary = BlueOnPrimaryDark,
    primaryContainer = BluePrimaryContainerDark,
    onPrimaryContainer = BlueOnPrimaryContainerDark,
    secondary = TealSecondaryDark,
    secondaryContainer = TealSecondaryContainerDark,
    onSecondaryContainer = TealOnSecondaryContainerDark,
    tertiary = VioletTertiaryDark,
    tertiaryContainer = VioletTertiaryContainerDark,
    surface = SurfaceDark,
    surfaceContainer = SurfaceContainerDark,
    onSurface = OnSurfaceDark,
    error = ErrorDark,
)

/**
 * `true` when decorative animations should be skipped.
 *
 * Provided by [BleExplorerTheme] from the user's "Reduce motion" setting combined with the
 * system "Remove animations" accessibility option (animator duration scale of 0).
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** `true` when the active colour scheme is dark; used for status colours. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * Application theme.
 *
 * Chooses light/dark from [themeMode], applies Material You dynamic colours on Android 12+
 * when [dynamicColor] is enabled, and publishes [LocalReducedMotion].
 *
 * @param themeMode SYSTEM follows the device setting.
 * @param dynamicColor use wallpaper-based colours where supported.
 * @param reduceMotion user preference to minimise animation.
 * @param content themed content.
 */
@Composable
fun BleExplorerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> DarkColors
        else -> LightColors
    }
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
    CompositionLocalProvider(
        LocalReducedMotion provides (reduceMotion || systemAnimationsOff),
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(colorScheme = colorScheme, typography = BleTypography, content = content)
    }
}
