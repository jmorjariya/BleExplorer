package com.example.bleexplorer.ui.theme

import androidx.compose.ui.graphics.Color

// Brand palette derived from a Bluetooth-blue seed (#0B57D0) using Material 3 tonal steps.
// Used when dynamic colour is unavailable (Android < 12) or disabled by the user.

internal val BluePrimaryLight = Color(0xFF0B57D0)
internal val BlueOnPrimaryLight = Color(0xFFFFFFFF)
internal val BluePrimaryContainerLight = Color(0xFFD8E2FF)
internal val BlueOnPrimaryContainerLight = Color(0xFF001A43)
internal val TealSecondaryLight = Color(0xFF006A6A)
internal val TealSecondaryContainerLight = Color(0xFF9CF1F0)
internal val TealOnSecondaryContainerLight = Color(0xFF002020)
internal val VioletTertiaryLight = Color(0xFF6B4FA0)
internal val VioletTertiaryContainerLight = Color(0xFFEBDDFF)
internal val SurfaceLight = Color(0xFFF9F9FF)
internal val SurfaceContainerLight = Color(0xFFEDEDF4)
internal val OnSurfaceLight = Color(0xFF1A1B20)
internal val ErrorLight = Color(0xFFBA1A1A)

internal val BluePrimaryDark = Color(0xFFADC6FF)
internal val BlueOnPrimaryDark = Color(0xFF002E69)
internal val BluePrimaryContainerDark = Color(0xFF004494)
internal val BlueOnPrimaryContainerDark = Color(0xFFD8E2FF)
internal val TealSecondaryDark = Color(0xFF80D5D4)
internal val TealSecondaryContainerDark = Color(0xFF004F4F)
internal val TealOnSecondaryContainerDark = Color(0xFF9CF1F0)
internal val VioletTertiaryDark = Color(0xFFD3BBFF)
internal val VioletTertiaryContainerDark = Color(0xFF523787)
internal val SurfaceDark = Color(0xFF111318)
internal val SurfaceContainerDark = Color(0xFF1E2025)
internal val OnSurfaceDark = Color(0xFFE2E2E9)
internal val ErrorDark = Color(0xFFFFB4AB)

/** Semantic colours for connection and signal states that must stay recognisable in every scheme. */
object StatusColors {
    val Connected = Color(0xFF2E7D32)
    val ConnectedDark = Color(0xFF81C784)
    val Connecting = Color(0xFFF9A825)
    val Error = Color(0xFFD32F2F)
    val ErrorDark = Color(0xFFEF9A9A)
    val Idle = Color(0xFF757575)
}
