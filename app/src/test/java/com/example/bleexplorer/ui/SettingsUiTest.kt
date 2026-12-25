package com.example.bleexplorer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.core.common.LogEntry
import com.example.bleexplorer.core.common.LogLevel
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.ThemeMode
import com.example.bleexplorer.presentation.settings.SettingsActions
import com.example.bleexplorer.presentation.settings.SettingsContent
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/** Settings screen behaviour. Tall, so nothing is scrolled out. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w400dp-h3000dp")
class SettingsUiTest {

    @get:Rule
    val compose = createComposeRule()

    private var settings by mutableStateOf(AppSettings())

    /** Verifies: choosing a theme changes the theme and nothing else. */
    @Test
    fun choosingAThemeChangesOnlyTheTheme() {
        show()
        compose.onNodeWithText("Dark").performClick()
        assertEquals(AppSettings(themeMode = ThemeMode.DARK), settings)
    }

    /** Verifies: wallpaper colours start off and can be switched on. */
    @Test
    fun wallpaperColoursCanBeSwitchedOn() {
        show()
        compose.onNodeWithText("Dynamic colour").assertIsOff().performClick()
        compose.onNodeWithText("Dynamic colour").assertIsOn()
        assertEquals(AppSettings(dynamicColor = true), settings)
    }

    /** Verifies: log entries appear on request. */
    @Test
    fun logIsShownOnRequest() {
        val entry = LogEntry(1, Instant.EPOCH, LogLevel.ERROR, "GATT", "Status 133")
        show(listOf(entry))
        compose.onNodeWithText("Status 133", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Show log").performClick()
        compose.onNodeWithText("Status 133", substring = true).assertIsDisplayed()
    }

    /** Verifies: an empty log cannot be exported or cleared. */
    @Test
    fun emptyLogCannotBeExportedOrCleared() {
        show()
        compose.onNodeWithText("Export").assertIsNotEnabled()
        compose.onNodeWithText("Clear").assertIsNotEnabled()
    }

    /** Shows the settings, without decorative motion. */
    private fun show(logs: List<LogEntry> = emptyList()) = compose.setContent {
        BleExplorerTheme(reduceMotion = true) {
            SettingsContent(settings, logs, SettingsActions(onUpdate = { settings = it(settings) }))
        }
    }
}
