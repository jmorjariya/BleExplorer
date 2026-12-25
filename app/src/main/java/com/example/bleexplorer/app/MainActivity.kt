package com.example.bleexplorer.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.presentation.navigation.BleExplorerApp
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import com.example.bleexplorer.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single activity hosting the Compose UI.
 *
 * The manifest declares `configChanges` for size/orientation changes so folding, unfolding,
 * rotation and multi-window resizing recompose the UI with the new window size instead of
 * recreating the activity. BLE state lives in singletons either way, so connections are
 * never dropped by a configuration change.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    /** Installs the splash screen (held until settings load), enables edge-to-edge and sets content. */
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.settings.value == null }
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            val dark = current.themeMode.isDark()
            LaunchedEffect(dark) { matchSystemBars(dark) }
            BleExplorerTheme(
                themeMode = current.themeMode,
                dynamicColor = current.dynamicColor,
                reduceMotion = current.reduceMotion,
            ) {
                BleExplorerApp()
            }
        }
    }

    /**
     * Keeps status and navigation bar icons legible when the app theme differs from the system's.
     *
     * @param dark whether the app shows its dark theme.
     */
    private fun matchSystemBars(dark: Boolean) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    /** Releases every GATT connection when the activity finishes (not on configuration changes). */
    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) viewModel.onAppFinishing()
        super.onDestroy()
    }
}
