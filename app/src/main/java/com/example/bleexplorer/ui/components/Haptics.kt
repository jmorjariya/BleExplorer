package com.example.bleexplorer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.bleexplorer.data.model.BleConnectionState

/**
 * Lets the user feel that a connection is ready or has failed. The steps in between, and the
 * state a screen opens with, are not felt.
 *
 * @param state connection state.
 */
@Composable
fun ConnectionHaptics(state: BleConnectionState) {
    val haptics = LocalHapticFeedback.current
    var last by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        if (state == last) return@LaunchedEffect
        last = state
        when (state) {
            BleConnectionState.READY -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            BleConnectionState.ERROR -> haptics.performHapticFeedback(HapticFeedbackType.Reject)
            else -> Unit
        }
    }
}
