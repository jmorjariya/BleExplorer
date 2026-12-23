package com.example.bleexplorer.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bleexplorer.core.common.LogLevel
import com.example.bleexplorer.data.bluetooth.ScanMode
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.ThemeMode
import com.example.bleexplorer.presentation.gatt.TimestampFormatter
import com.example.bleexplorer.ui.theme.MonoTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Settings screen: appearance, scanning, connection and diagnostics. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val viewModel = hiltViewModel<SettingsViewModel>()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    var showLogs by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val export =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) {
                val text = viewModel.exportLogs()
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(
                            uri
                        )?.use { it.write(text.toByteArray()) }
                    }
                }
            }
        }
    val update = viewModel::update
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(), contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { AppearanceSection(settings, update) }
                item { ScanSection(settings, update) }
                item { ConnectionSection(settings, update) }
                item {
                    Section("Diagnostics") {
                        Text(
                            "${logs.size} log entries",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                showLogs = !showLogs
                            }) { Text(if (showLogs) "Hide log" else "Show log") }
                            TextButton(
                                onClick = { export.launch("ble-explorer-log.txt") },
                                enabled = logs.isNotEmpty()
                            ) { Text("Export") }
                            TextButton(
                                onClick = viewModel::clearLogs,
                                enabled = logs.isNotEmpty()
                            ) { Text("Clear") }
                        }
                    }
                }
                if (showLogs) {
                    items(logs.asReversed().take(200), key = { it.id }) { entry ->
                        Text(
                            "${TimestampFormatter.format(entry.timestamp)} ${entry.level.name.first()} [${entry.tag}] ${entry.message}",
                            style = MonoTextStyle,
                            color = when (entry.level) {
                                LogLevel.ERROR -> MaterialTheme.colorScheme.error
                                LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Theme, dynamic colour and motion settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSection(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit
) {
    Section("Appearance") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = settings.themeMode == mode,
                    onClick = { update { it.copy(themeMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                ) { Text(mode.label) }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            SwitchRow(
                "Dynamic colour",
                "Use colours from your wallpaper",
                settings.dynamicColor
            ) { v -> update { it.copy(dynamicColor = v) } }
        }
        SwitchRow(
            "Reduce motion",
            "Disable decorative animations",
            settings.reduceMotion
        ) { v -> update { it.copy(reduceMotion = v) } }
    }
}

/** Scan duration and mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSection(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    Section("Scanning") {
        val timeout = settings.scanTimeoutSeconds
        SettingSlider(
            timeout.toFloat(),
            0f..120f,
            { v -> (v / 5).roundToInt() * 5 },
            { if (it == 0) "Scan timeout: none" else "Scan timeout: ${it}s" }) { v ->
            update { it.copy(scanTimeoutSeconds = v) }
        }
        Text("Scan mode", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ScanMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = settings.scanMode == mode,
                    onClick = { update { it.copy(scanMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(index, ScanMode.entries.size),
                ) { Text(mode.label) }
            }
        }
    }
}

/** Connection timeout, reconnect, MTU and RSSI polling. */
@Composable
private fun ConnectionSection(
    settings: AppSettings,
    update: ((AppSettings) -> AppSettings) -> Unit
) {
    Section("Connection") {
        SettingSlider(
            settings.connectionTimeoutSeconds.toFloat(),
            5f..60f,
            { it.roundToInt() },
            { "Connection timeout: ${it}s" }) { v ->
            update { it.copy(connectionTimeoutSeconds = v) }
        }
        SwitchRow(
            "Auto-reconnect",
            "Reconnect with back-off after unexpected disconnections",
            settings.autoReconnect
        ) { v ->
            update { it.copy(autoReconnect = v) }
        }
        SwitchRow(
            "Request maximum MTU",
            "Negotiate MTU 517 after connecting",
            settings.autoRequestMtu
        ) { v ->
            update { it.copy(autoRequestMtu = v) }
        }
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
    Text(label(quantize(state.value)))
    Slider(
        state = state,
        onValueChange = { state.value = it },
        onValueChangeFinished = { onCommit(quantize(state.value)) },
    )
}

/**
 * Titled settings card.
 *
 * @param title section title.
 * @param content section rows.
 */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/**
 * Accessible switch row; the whole row is the toggle target.
 *
 * @param title setting name.
 * @param subtitle explanation.
 * @param checked current value.
 * @param onChange called with the new value.
 */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
