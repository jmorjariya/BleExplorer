package com.example.bleexplorer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.bleexplorer.data.model.BleConnectionState

/**
 * Indeterminate progress bar visible only while connecting, discovering or disconnecting.
 *
 * @param state connection state.
 * @param modifier layout modifier.
 */
@Composable
fun ConnectionProgress(state: BleConnectionState, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = state.isTransitioning,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
