package com.example.bleexplorer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Material 3 type scale with heavier headings, so screens can be scanned by their titles.
 *
 * Letters look further apart the larger they are, so headings are set tighter with size, in both
 * directions. Running text needs no extra spacing; small text keeps the little that Material adds.
 */
val BleTypography: Typography = Typography().run {
    copy(
        headlineMedium = headlineMedium.heading(lineHeight = 34.sp, tracking = (-0.02).em),
        headlineSmall = headlineSmall.heading(lineHeight = 30.sp, tracking = (-0.015).em),
        titleLarge = titleLarge.heading(lineHeight = 28.sp, tracking = (-0.01).em),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Bold copy of this style with the given spacing between lines and letters. */
private fun TextStyle.heading(lineHeight: TextUnit, tracking: TextUnit): TextStyle =
    copy(fontWeight = FontWeight.Bold, lineHeight = lineHeight, letterSpacing = tracking)

/** Monospaced style for UUIDs, MAC addresses and hex payloads, where alignment matters. */
val MonoTextStyle: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
)

/**
 * Gives all digits the same width, so numbers that update in place do not make text jump.
 *
 * @return a copy of this style with tabular digits.
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
