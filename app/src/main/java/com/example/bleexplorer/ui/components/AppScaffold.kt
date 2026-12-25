package com.example.bleexplorer.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer

/**
 * Screen frame with a translucent title bar that content scrolls under.
 *
 * @param title title bar content.
 * @param onBack navigates back, or `null` to hide the back button.
 * @param scrollState scroll position of the content, or `null` when it never touches the bar.
 * @param actions buttons at the end of the title bar.
 * @param snackbar messages to show, if the screen has any.
 * @param floatingActionButton main action, if the screen has one.
 * @param showTitleBar `false` to leave all the room to the content for a while.
 * @param content the screen, which must apply the given padding. To pass under the title bar,
 *   scrolling content applies it inside the scrolling area, see [screenPadding].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    title: @Composable () -> Unit,
    onBack: (() -> Unit)? = null,
    scrollState: ScrollableState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbar: SnackbarHostState? = null,
    floatingActionButton: @Composable () -> Unit = {},
    showTitleBar: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    val screen = rememberGraphicsLayer()
    Scaffold(
        // The screen already ends above the keyboard, and the system's bar is below that.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime),
        topBar = {
            if (showTitleBar) {
                TopAppBar(
                    title = title,
                    modifier = if (scrollState != null) Modifier.backdrop(screen, background) else Modifier,
                    navigationIcon = {
                        onBack?.let {
                            IconButton(onClick = it) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                            }
                        }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            }
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floatingActionButton,
    ) { padding ->
        Box(if (scrollState != null) Modifier.copyTo(screen, background) else Modifier) { content(padding) }
    }
}

/**
 * Shows a message in the snackbar and reports when it is gone, so it does not appear again.
 *
 * @param message what to show, or `null` for nothing.
 * @param snackbar where to show it.
 * @param onShown called once the message has disappeared.
 */
@Composable
fun SnackbarEffect(message: String?, snackbar: SnackbarHostState, onShown: () -> Unit) {
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        snackbar.showSnackbar(message)
        currentOnShown()
    }
}
