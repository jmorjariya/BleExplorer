package com.example.bleexplorer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text must be readable on the backgrounds it is used on (WCAG AA) in both brand schemes. */
class ThemeColorsTest {

    private data class Theme(
        val name: String,
        val scheme: ColorScheme,
        val status: StatusColors,
        val dark: Boolean,
    )

    private val themes = listOf(
        Theme("light", LightColors, LightStatusColors, dark = false),
        Theme("dark", DarkColors, DarkStatusColors, dark = true),
    )

    /** Verifies: each "on" colour is readable on the role it is paired with. */
    @Test
    fun textRolesAreReadable() = themes.forEach { theme ->
        with(theme.scheme) {
            mapOf(
                "primary" to (onPrimary to primary),
                "primaryContainer" to (onPrimaryContainer to primaryContainer),
                "secondary" to (onSecondary to secondary),
                "secondaryContainer" to (onSecondaryContainer to secondaryContainer),
                "tertiary" to (onTertiary to tertiary),
                "tertiaryContainer" to (onTertiaryContainer to tertiaryContainer),
                "error" to (onError to error),
                "errorContainer" to (onErrorContainer to errorContainer),
                "surface" to (onSurface to surface),
                "surfaceContainerHighest" to (onSurface to surfaceContainerHighest),
                "variant on card" to (onSurfaceVariant to card(theme.dark)),
                "variant on surfaceContainerHighest" to (onSurfaceVariant to surfaceContainerHighest),
                "inverseSurface" to (inverseOnSurface to inverseSurface),
                "stop button" to (onTertiaryFixed to tertiaryFixedDim),
                "primary text on card" to (primary to card(theme.dark)),
                "error text on card" to (error to card(theme.dark)),
            )
        }.forEach { (role, pair) -> assertReadable("${theme.name} $role", pair.first, pair.second) }
    }

    /** Verifies: status labels are readable on cards, selected cards and the screen background. */
    @Test
    fun statusColoursAreReadable() = themes.forEach { theme ->
        val backgrounds = listOf(
            theme.scheme.card(theme.dark),
            theme.scheme.selectedCard(theme.dark),
            theme.scheme.surface,
        )
        val states = with(theme.status) {
            mapOf("connected" to connected, "connecting" to connecting, "error" to error, "idle" to idle)
        }
        states.forEach { (state, color) ->
            backgrounds.forEach { assertReadable("${theme.name} $state", color, it) }
        }
    }

    /** Verifies: hero text is readable along the whole gradient. */
    @Test
    fun heroTextIsReadableOnTheWholeGradient() = themes.forEach { theme ->
        val hero = heroColors(theme.scheme, theme.dark)
        (0..GRADIENT_STEPS).forEach { step ->
            val background = lerp(hero.gradient.first(), hero.gradient.last(), step / GRADIENT_STEPS.toFloat())
            assertReadable("${theme.name} hero at step $step", hero.content, background)
        }
    }

    /** Verifies: tags do not melt into the card behind them, selected or not. */
    @Test
    fun tagsStandOutOnCards() = themes.forEach { theme ->
        with(theme.scheme) {
            listOf(card(theme.dark), selectedCard(theme.dark)).forEach { card ->
                mapOf(
                    "neutral" to surfaceContainerHighest,
                    "primary" to primaryContainer,
                    "secondary" to secondaryContainer,
                    "tertiary" to tertiaryContainer,
                ).forEach { (tone, tag) ->
                    val contrast = contrast(tag, card)
                    assertTrue("${theme.name} $tone tag: only $contrast", contrast >= MIN_TAG_CONTRAST)
                }
            }
        }
    }

    /** Verifies: no role was forgotten, which would show up as Material's default purple. */
    @Test
    fun everyRoleBelongsToTheBrandPalette() = themes.forEach { theme ->
        val defaults = roles(if (theme.dark) darkColorScheme() else lightColorScheme())
        val forgotten = roles(theme.scheme)
            .filter { (role, color) -> color == defaults[role] && color != Color.White && color != Color.Black }
        assertTrue("${theme.name} roles left at the default: ${forgotten.keys}", forgotten.isEmpty())
    }

    /** All colour roles by getter name, so roles added by Material later are covered too. */
    private fun roles(scheme: ColorScheme): Map<String, Color> = ColorScheme::class.java.methods
        .filter { it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.javaPrimitiveType }
        .associate { it.name.removePrefix("get").substringBefore('-') to Color((it.invoke(scheme) as Long).toULong()) }

    /** Expects enough contrast between a text and its background. */
    private fun assertReadable(what: String, text: Color, background: Color) {
        val contrast = contrast(text, background)
        assertTrue("$what: contrast is only $contrast", contrast >= MIN_TEXT_CONTRAST)
    }

    /** WCAG contrast ratio. */
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5f
        const val MIN_TAG_CONTRAST = 1.1f
        const val GRADIENT_STEPS = 10
    }
}
