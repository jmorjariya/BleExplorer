package com.example.bleexplorer.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.data.local.AppSettings
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.domain.repository.BleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Activity-level ViewModel exposing theme settings and app-exit cleanup. */
@HiltViewModel
class MainViewModel @Inject constructor(
    preferences: DevicePreferences,
    private val repository: BleRepository,
) : ViewModel() {
    /** Settings used to pick the theme; `null` until loaded to avoid a theme flash. */
    val settings: StateFlow<AppSettings?> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Stops scanning and disconnects every device when the user leaves the app for good. */
    fun onAppFinishing() {
        repository.stopScan()
        repository.disconnectAll()
    }
}
