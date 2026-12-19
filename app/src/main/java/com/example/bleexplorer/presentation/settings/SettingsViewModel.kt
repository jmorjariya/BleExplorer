package com.example.bleexplorer.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.common.DiagnosticLogger
import com.example.bleexplorer.core.common.LogEntry
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.DevicePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for settings and the diagnostic log.
 *
 * Settings are persisted immediately on every change through DataStore.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: DevicePreferences,
    private val logger: DiagnosticLogger,
) : ViewModel() {

    /** Current settings. */
    val settings: StateFlow<AppSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** Diagnostic log entries. */
    val logs: StateFlow<List<LogEntry>> = logger.entries

    /**
     * Applies and persists a settings change.
     *
     * @param transform maps current settings to new ones.
     */
    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { preferences.update(transform) }
    }

    /** Clears the diagnostic log. */
    fun clearLogs() = logger.clear()

    /**
     * Returns the diagnostic log as text for export.
     *
     * @return formatted log.
     */
    fun exportLogs(): String = logger.export()
}
