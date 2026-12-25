package com.example.bleexplorer.presentation.scanner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.ui.components.HeroCard
import com.example.bleexplorer.ui.components.RollingText
import com.example.bleexplorer.ui.components.ScanningAnimation
import com.example.bleexplorer.ui.components.radarBlips
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.revealEnter
import com.example.bleexplorer.ui.theme.revealExit
import com.example.bleexplorer.ui.theme.tabularNumbers
import kotlinx.coroutines.delay

private const val MILLIS_PER_SECOND = 1_000

/**
 * Gradient card with the radar, what the scan is doing, how many devices it found and how long
 * it has left.
 *
 * @param state UI state.
 * @param modifier layout modifier.
 */
@Composable
fun ScanHeader(state: ScannerUiState, modifier: Modifier = Modifier) {
    val status = state.scanStatus
    val blips = remember(state.devices) { radarBlips(state.devices) }
    HeroCard(modifier) { hero ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScanningAnimation(
                isScanning = status.isScanning,
                size = 96.dp,
                blips = blips,
                color = hero.content,
                accent = hero.accent,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RollingText(scanHeadline(state), MaterialTheme.typography.titleLarge)
                RollingText(
                    deviceCount(state.devices.size, state.totalDevices),
                    MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    Modifier.testTag("deviceCount"),
                )
                stopReason(status)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                ScanProgress(status)
            }
        }
    }
}

/**
 * Short description of the scan state.
 *
 * @param state UI state.
 * @return the headline.
 */
private fun scanHeadline(state: ScannerUiState): String {
    val status = state.scanStatus
    return when {
        status.isScanning -> "Scanning…"
        status.errorMessage != null -> "Scan stopped"
        status.stoppedByTimeout -> "Scan finished"
        // The banner above explains why.
        state.availability != BluetoothAvailability.ON || state.locationServicesOff -> "Not scanning"
        else -> "Ready to scan"
    }
}

/**
 * Explains why the last scan ended, unless the user stopped it.
 *
 * @param status scan lifecycle.
 * @return the reason, or `null` if there is nothing to explain.
 */
private fun stopReason(status: ScanStatus): String? = when {
    status.isScanning -> null
    status.errorMessage != null -> status.errorMessage
    status.stoppedByTimeout ->
        status.timeoutMillis?.let { "Time limit of ${it / MILLIS_PER_SECOND}s reached" }

    else -> null
}

/**
 * Describes how many devices are listed.
 *
 * @param shown devices left after filtering.
 * @param total devices found.
 * @return the description.
 */
private fun deviceCount(shown: Int, total: Int): String {
    val noun = if (total == 1) "device" else "devices"
    return if (shown == total) "$total $noun" else "$shown of $total $noun shown"
}

/**
 * Elapsed time, shown while a scan is running.
 *
 * @param status scan lifecycle.
 */
@Composable
private fun ScanProgress(status: ScanStatus) {
    AnimatedVisibility(status.isScanning, enter = revealEnter(), exit = revealExit()) {
        // Every scan gets its own clock, so none starts with the last value of the one before.
        key(status.startedAtMillis) { ScanClock(status) }
    }
}

/**
 * Seconds since the scan started and, when it stops by itself, how much of its time is used.
 *
 * @param status scan lifecycle.
 */
@Composable
private fun ScanClock(status: ScanStatus) {
    val start = status.startedAtMillis ?: return
    val elapsed by produceState(secondsSince(start), status.isScanning) {
        while (status.isScanning) {
            value = secondsSince(start)
            delay(MILLIS_PER_SECOND.toLong())
        }
    }
    val timeout = status.timeoutMillis?.let { it / MILLIS_PER_SECOND }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (timeout == null) "${elapsed}s" else "${elapsed}s of ${timeout}s",
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        )
        if (timeout != null) TimeoutBar(elapsed.toFloat() / timeout)
    }
}

/** Whole seconds since a point in time. */
private fun secondsSince(startMillis: Long): Long =
    (System.currentTimeMillis() - startMillis) / MILLIS_PER_SECOND

/**
 * Bar that moves steadily between the once-a-second updates.
 *
 * @param fraction share of the scan time used, 0 to 1.
 */
@Composable
private fun TimeoutBar(fraction: Float) {
    val progress = animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (LocalReducedMotion.current) {
            snap()
        } else {
            tween(MILLIS_PER_SECOND, easing = LinearEasing)
        },
        label = "scanProgress",
    )
    LinearProgressIndicator(
        progress = { progress.value },
        modifier = Modifier.fillMaxWidth(),
        color = LocalContentColor.current,
        trackColor = LocalContentColor.current.copy(alpha = 0.25f),
    )
}
