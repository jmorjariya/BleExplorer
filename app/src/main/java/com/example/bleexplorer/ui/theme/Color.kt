package com.example.bleexplorer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand palette: teal leads, ocean blue supports it and apricot is the warm accent, on neutrals
// with a hint of teal. The number in each name is the Material tone (0 is black, 100 is white).
// The splash screen and app icon use Teal40, Teal90 and Blue40 through res/values/colors.xml.
// Used unless the user turns on wallpaper colours.

private val Teal10 = Color(0xFF002020)
private val Teal20 = Color(0xFF003737)
private val Teal30 = Color(0xFF004F50)
private val Teal40 = Color(0xFF006A6A)
private val Teal80 = Color(0xFF4CDADA)
private val Teal90 = Color(0xFF9CF1F0)

private val Blue10 = Color(0xFF001A43)
private val Blue20 = Color(0xFF002E69)
private val Blue30 = Color(0xFF123F78)
private val Blue40 = Color(0xFF0B57D0)
private val Blue80 = Color(0xFFADC6FF)
private val Blue90 = Color(0xFFD8E2FF)

private val Apricot10 = Color(0xFF2C1600)
private val Apricot20 = Color(0xFF4A2800)
private val Apricot30 = Color(0xFF5F3B0F)
private val Apricot40 = Color(0xFF8B5000)
private val Apricot80 = Color(0xFFFFB870)
private val Apricot90 = Color(0xFFFFDCBE)

private val Red20 = Color(0xFF690005)
private val Red30 = Color(0xFF93000A)
private val Red40 = Color(0xFFBA1A1A)
private val Red80 = Color(0xFFFFB4AB)
private val Red90 = Color(0xFFFFDAD6)

private val Neutral4 = Color(0xFF090F0F)
private val Neutral6 = Color(0xFF0E1514)
private val Neutral10 = Color(0xFF161D1D)
private val Neutral12 = Color(0xFF1A2121)
private val Neutral17 = Color(0xFF252B2B)
private val Neutral20 = Color(0xFF2B3232)
private val Neutral22 = Color(0xFF303636)
private val Neutral24 = Color(0xFF343A3A)
private val Neutral87 = Color(0xFFD5DBDA)
private val Neutral90 = Color(0xFFDDE4E3)
private val Neutral92 = Color(0xFFE3E9E8)
private val Neutral94 = Color(0xFFE9EFEE)
private val Neutral95 = Color(0xFFECF2F1)
private val Neutral96 = Color(0xFFEFF5F4)
private val Neutral98 = Color(0xFFF4FBFA)

private val NeutralVariant30 = Color(0xFF3F4948)
private val NeutralVariant50 = Color(0xFF6F7979)
private val NeutralVariant60 = Color(0xFF889392)
private val NeutralVariant80 = Color(0xFFBEC9C8)
private val NeutralVariant90 = Color(0xFFDAE5E4)

/** Adds the accent roles that look the same in the light and the dark theme. */
private fun ColorScheme.withFixedAccents(): ColorScheme = copy(
    primaryFixed = Teal90,
    primaryFixedDim = Teal80,
    onPrimaryFixed = Teal10,
    onPrimaryFixedVariant = Teal30,
    secondaryFixed = Blue90,
    secondaryFixedDim = Blue80,
    onSecondaryFixed = Blue10,
    onSecondaryFixedVariant = Blue30,
    tertiaryFixed = Apricot90,
    tertiaryFixedDim = Apricot80,
    onTertiaryFixed = Apricot10,
    onTertiaryFixedVariant = Apricot30,
)

internal val LightColors = lightColorScheme(
    primary = Teal40,
    onPrimary = Color.White,
    primaryContainer = Teal90,
    onPrimaryContainer = Teal30,
    inversePrimary = Teal80,
    secondary = Blue40,
    onSecondary = Color.White,
    secondaryContainer = Blue90,
    onSecondaryContainer = Blue30,
    tertiary = Apricot40,
    onTertiary = Color.White,
    tertiaryContainer = Apricot90,
    onTertiaryContainer = Apricot30,
    background = Neutral98,
    onBackground = Neutral10,
    surface = Neutral98,
    onSurface = Neutral10,
    surfaceVariant = NeutralVariant90,
    onSurfaceVariant = NeutralVariant30,
    surfaceTint = Teal40,
    inverseSurface = Neutral20,
    inverseOnSurface = Neutral95,
    error = Red40,
    onError = Color.White,
    errorContainer = Red90,
    onErrorContainer = Red30,
    outline = NeutralVariant50,
    outlineVariant = NeutralVariant80,
    surfaceBright = Neutral98,
    surfaceDim = Neutral87,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Neutral96,
    surfaceContainer = Neutral94,
    surfaceContainerHigh = Neutral92,
    surfaceContainerHighest = Neutral90,
).withFixedAccents()

internal val DarkColors = darkColorScheme(
    primary = Teal80,
    onPrimary = Teal20,
    primaryContainer = Teal30,
    onPrimaryContainer = Teal90,
    inversePrimary = Teal40,
    secondary = Blue80,
    onSecondary = Blue20,
    secondaryContainer = Blue30,
    onSecondaryContainer = Blue90,
    tertiary = Apricot80,
    onTertiary = Apricot20,
    tertiaryContainer = Apricot30,
    onTertiaryContainer = Apricot90,
    background = Neutral6,
    onBackground = Neutral90,
    surface = Neutral6,
    onSurface = Neutral90,
    surfaceVariant = NeutralVariant30,
    onSurfaceVariant = NeutralVariant80,
    surfaceTint = Teal80,
    inverseSurface = Neutral90,
    inverseOnSurface = Neutral20,
    error = Red80,
    onError = Red20,
    errorContainer = Red30,
    onErrorContainer = Red90,
    outline = NeutralVariant60,
    outlineVariant = NeutralVariant30,
    surfaceBright = Neutral24,
    surfaceDim = Neutral6,
    surfaceContainerLowest = Neutral4,
    surfaceContainerLow = Neutral10,
    surfaceContainer = Neutral12,
    surfaceContainerHigh = Neutral17,
    surfaceContainerHighest = Neutral22,
).withFixedAccents()

/**
 * Colours for connection and signal states. Their meaning must not change with the colour
 * scheme, so they are fixed per light/dark theme. All are readable as text on cards.
 */
@Immutable
data class StatusColors(
    val connected: Color,
    val connecting: Color,
    val error: Color,
    val idle: Color,
) {
    /** Fixed colours still used by components that have not moved to the themed ones. */
    companion object {
        val Connected = Color(0xFF2E7D32)
        val ConnectedDark = Color(0xFF81C784)
        val Connecting = Color(0xFFF9A825)
        val Error = Color(0xFFD32F2F)
        val ErrorDark = Color(0xFFEF9A9A)
        val Idle = Color(0xFF757575)
    }
}

internal val LightStatusColors = StatusColors(
    connected = Color(0xFF176F31),
    connecting = Color(0xFF8F5300),
    error = Red40,
    idle = Color(0xFF5A6665),
)

internal val DarkStatusColors = StatusColors(
    connected = Color(0xFF7EDB92),
    connecting = Color(0xFFF5BF48),
    error = Red80,
    idle = Color(0xFFB0BBBA),
)
