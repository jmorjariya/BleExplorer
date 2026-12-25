package com.example.bleexplorer.presentation.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.common.LogEntry
import com.example.bleexplorer.core.common.LogLevel
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.ThemeMode
import com.example.bleexplorer.presentation.gatt.TimestampFormatter
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.components.SectionCard
import com.example.bleexplorer.ui.components.SwitchRow
import com.example.bleexplorer.ui.components.rememberLogExport
import com.example.bleexplorer.ui.components.screenPadding
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.animatedItem
import com.example.bleexplorer.ui.theme.tabularNumbers
import kotlin.math.roundToInt

/** Log entries shown on the settings screen; the export contains all of them. */
private const val SHOWN_LOG_ENTRIES = 200

/** User actions on the settings screen, grouped for the stateless content composable. */
data class SettingsActions(
    val onUpdate: ((AppSettings) -> AppSettings) -> Unit = {},
    val onExportLogs: () -> Unit = {},
    val onClearLogs: () -> Unit = {},
)

/** Settings screen: appearance, scanning, connection and diagnostics. */
@Composable
fun SettingsScreen() {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val exportLog = rememberLogExport(viewModel::exportLogs) { snackbar.showSnackbar(it) }
    val listState = rememberLazyListState()
    AppScaffold(
        title = { Text("Settings") },
        scrollState = listState,
        snackbar = snackbar,
    ) { padding ->
        SettingsContent(
            settings = settings,
            logs = logs,
            actions = SettingsActions(
                onUpdate = viewModel::update,
                onExportLogs = { exportLog("ble-explorer-log.txt") },
                onClearLogs = viewModel::clearLogs,
            ),
            listState = listState,
            bars = padding,
        )
    }
}

/**
 * Stateless settings list, used by [SettingsScreen] and UI tests.
 *
 * @param settings current settings.
 * @param logs diagnostic log, oldest first.
 * @param actions user actions.
 * @param modifier layout modifier.
 * @param listState scroll state.
 * @param bars space taken up by bars, which content scrolls under.
 */
@Composable
fun SettingsContent(
    settings: AppSettings,
    logs: List<LogEntry>,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bars: PaddingValues = PaddingValues(),
) {
    var showLogs by rememberSaveable { mutableStateOf(false) }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            state = listState,
            contentPadding = screenPadding(bars),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { AppearanceSection(settings, actions.onUpdate) }
            item { ScanSection(settings, actions.onUpdate) }
            item { ConnectionSection(settings, actions.onUpdate) }
            item {
                DiagnosticsSection(logs.size, showLogs, { showLogs = !showLogs }, actions)
            }
            if (showLogs) {
                items(logs.asReversed().take(SHOWN_LOG_ENTRIES), key = { it.id }) { entry ->
                    LogLine(entry, animatedItem())
                }
            }
        }
    }
}

/**
 * Log size with the show, export and clear buttons.
 *
 * @param entryCount number of log entries.
 * @param shown whether the log is open.
 * @param onToggle opens or closes the log.
 * @param actions user actions.
 */
@Composable
private fun DiagnosticsSection(
    entryCount: Int,
    shown: Boolean,
    onToggle: () -> Unit,
    actions: SettingsActions,
) {
    SectionCard("Diagnostics", Icons.Filled.BugReport) {
        Text("$entryCount log entries", style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onToggle) { Text(if (shown) "Hide log" else "Show log") }
            TextButton(onClick = actions.onExportLogs, enabled = entryCount > 0) { Text("Export") }
            TextButton(onClick = actions.onClearLogs, enabled = entryCount > 0) { Text("Clear") }
        }
    }
}

/**
 * One diagnostic log entry.
 *
 * @param entry the entry.
 * @param modifier layout modifier.
 */
@Composable
private fun LogLine(entry: LogEntry, modifier: Modifier = Modifier) = Text(
    "${TimestampFormatter.format(entry.timestamp)} ${entry.level.name.first()} [${entry.tag}] ${entry.message}",
    modifier,
    style = MonoTextStyle,
    color = when (entry.level) {
        LogLevel.ERROR -> MaterialTheme.colorScheme.error
        LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurface
    },
)

/** Theme, dynamic colour and motion settings. */
@Composable
private fun AppearanceSection(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit
) {
    SectionCard("Appearance", Icons.Filled.Palette) {
        ChoiceRow(ThemeMode.entries, settings.themeMode, { it.label }) { mode ->
            update { it.copy(themeMode = mode) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SwitchRow(
                "Dynamic colour",
                settings.dynamicColor,
                onChange = { v -> update { it.copy(dynamicColor = v) } },
                subtitle = "Use colours from your wallpaper instead of the app's own",
            )
        }
        SwitchRow(
            "Reduce motion",
            settings.reduceMotion,
            onChange = { v -> update { it.copy(reduceMotion = v) } },
            subtitle = "Switch off decorative animations",
        )
    }
}

/** Scan duration and mode. */
@Composable
private fun ScanSection(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard("Scanning", Icons.Filled.Radar) {
        SettingSlider(
            settings.scanTimeoutSeconds.toFloat(),
            0f..120f,
            { v -> (v / 5).roundToInt() * 5 },
            { if (it == 0) "Scan timeout: none" else "Scan timeout: ${it}s" }) { v ->
            update { it.copy(scanTimeoutSeconds = v) }
        }
        Text("Scan mode", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(ScanMode.entries, settings.scanMode, { it.label }) { mode ->
            update { it.copy(scanMode = mode) }
        }
    }
}

/** Connection timeout, reconnect, MTU and RSSI polling. */
@Composable
private fun ConnectionSection(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit
) {
    SectionCard("Connection", Icons.Filled.Link) {
        SettingSlider(
            settings.connectionTimeoutSeconds.toFloat(),
            5f..60f,
            { it.roundToInt() },
            { "Connection timeout: ${it}s" }) { v ->
            update { it.copy(connectionTimeoutSeconds = v) }
        }
        SwitchRow(
            "Auto-reconnect",
            settings.autoReconnect,
            onChange = { v -> update { it.copy(autoReconnect = v) } },
            subtitle = "Reconnect with back-off after unexpected disconnections",
        )
        SwitchRow(
            "Request maximum MTU",
            settings.autoRequestMtu,
            onChange = { v -> update { it.copy(autoRequestMtu = v) } },
            subtitle = "Negotiate MTU 517 after connecting",
        )
        SettingSlider(
            settings.rssiPollingMillis.toFloat(),
            250f..5_000f,
            { v -> ((v / 250).roundToInt() * 250).coerceAtLeast(250) },
            { "Periodic RSSI interval: $it ms" }) { v ->
            update { it.copy(rssiPollingMillis = v.toLong()) }
        }
    }
}

/**
 * Labelled slider that shows the value live while dragging and persists it only when the
 * drag ends, so DataStore is not written on every movement.
 *
 * @param value stored value.
 * @param range allowed range.
 * @param quantize converts the raw slider position to the stored integer value.
 * @param label renders the label for a quantized value.
 * @param onCommit persists the quantized value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    quantize: (Float) -> Int,
    label: (Int) -> String,
    onCommit: (Int) -> Unit,
) {
    val state = remember(value) { SliderState(value, 0, range) }
    Column {
        Text(
            label(quantize(state.value)),
            style = MaterialTheme.typography.bodyLarge.tabularNumbers(),
        )
        Slider(
            state = state,
            onValueChange = { state.value = it },
            onValueChangeFinished = { onCommit(quantize(state.value)) },
        )
    }
}
