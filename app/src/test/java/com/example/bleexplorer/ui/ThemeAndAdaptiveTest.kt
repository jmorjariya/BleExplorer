package com.example.bleexplorer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.local.ThemeMode
import com.example.bleexplorer.presentation.scanner.ScannerActions
import com.example.bleexplorer.presentation.scanner.ScannerContent
import com.example.bleexplorer.presentation.scanner.ScannerUiState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Light/dark themes and the adaptive decisions for compact and expanded windows. */
@OptIn(androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi::class)
@RunWith(AndroidJUnit4::class)
class ThemeAndAdaptiveTest {

    @get:Rule
    val compose = createComposeRule()

    /** Bottom navigation variants Material 3 may choose for compact widths. */
    private val bottomBars = setOf(
        NavigationSuiteType.NavigationBar,
        NavigationSuiteType.ShortNavigationBarCompact,
        NavigationSuiteType.ShortNavigationBarMedium,
    )

    /** Verifies: light theme has light surface. */
    @Test
    fun lightThemeHasLightSurface() {
        var luminance = 0f
        compose.setContent {
            BleExplorerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                luminance = MaterialTheme.colorScheme.surface.luminance()
                ScannerContent(ScannerUiState(), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("BLE Scanner").assertIsDisplayed()
        assertTrue(luminance > 0.5f)
    }

    /** Verifies: dark theme has dark surface. */
    @Test
    fun darkThemeHasDarkSurface() {
        var luminance = 1f
        compose.setContent {
            BleExplorerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                luminance = MaterialTheme.colorScheme.surface.luminance()
                ScannerContent(ScannerUiState(), UiTestData.permissions(), null, {}, ScannerActions())
            }
        }
        compose.onNodeWithText("BLE Scanner").assertIsDisplayed()
        assertTrue(luminance < 0.2f)
    }

    /** Verifies: compact window uses bottom bar and single pane. */
    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun compactWindowUsesBottomBarAndSinglePane() {
        var type: NavigationSuiteType? = null
        var panes = 0
        compose.setContent {
            val info = currentWindowAdaptiveInfo()
            type = NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
            panes = calculatePaneScaffoldDirective(info).maxHorizontalPartitions
        }
        compose.waitForIdle()
        assertTrue(type in bottomBars)
        assertEquals(1, panes)
    }

    /** Verifies: expanded window uses rail and two panes. */
    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun expandedWindowUsesRailAndTwoPanes() {
        var type: NavigationSuiteType? = null
        var panes = 0
        compose.setContent {
            val info = currentWindowAdaptiveInfo()
            type = NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
            panes = calculatePaneScaffoldDirective(info).maxHorizontalPartitions
        }
        compose.waitForIdle()
        assertTrue("expected a rail but was $type", type !in bottomBars && type != NavigationSuiteType.None)
        assertEquals(2, panes)
    }
}
