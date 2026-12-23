package com.example.bleexplorer.presentation.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.bluetooth.BluetoothAvailability
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.domain.repository.ScanStatus
import com.example.bleexplorer.domain.usecase.ConnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.DisconnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.StartScanUseCase
import com.example.bleexplorer.domain.usecase.StopScanUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Everything the scanner screen renders.
 *
 * @property availability Bluetooth adapter state.
 * @property scanStatus scan lifecycle.
 * @property devices filtered and sorted devices.
 * @property totalDevices number of devices before filtering.
 * @property connectionStates connection state per address.
 * @property filter active filters.
 * @property sortBySignal sort strongest first.
 * @property locationServicesOff Android ≤ 11 with location services switched off.
 * @property permissionsRequested whether permissions were ever requested.
 * @property message one-shot message for a snackbar.
 */
data class ScannerUiState(
    val availability: BluetoothAvailability = BluetoothAvailability.ON,
    val scanStatus: ScanStatus = ScanStatus(),
    val devices: List<BleDevice> = emptyList(),
    val totalDevices: Int = 0,
    val connectionStates: Map<String, BleConnectionState> = emptyMap(),
    val filter: ScanFilterState = ScanFilterState(),
    val sortBySignal: Boolean = true,
    val locationServicesOff: Boolean = false,
    val permissionsRequested: Boolean = false,
    val message: String? = null,
)

/**
 * ViewModel for the scanner list.
 *
 * Holds only UI state (filters, sorting, messages); the scan and the discovered devices live
 * in the singleton repository so they survive configuration changes and are shared with the
 * detail pane.
 */
@HiltViewModel
class BleScannerViewModel @Inject constructor(
    private val repository: BleRepository,
    private val preferences: DevicePreferences,
    private val startScan: StartScanUseCase,
    private val stopScan: StopScanUseCase,
    private val connectDevice: ConnectDeviceUseCase,
    private val disconnectDevice: DisconnectDeviceUseCase,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())

    /** UI state combining repository flows with local filter/sort state. */
    val uiState: StateFlow<ScannerUiState> = combine(
        repository.bluetoothAvailability,
        repository.scanStatus,
        repository.discoveredDevices,
        repository.connections.map { all -> all.mapValues { it.value.state } },
        combine(local, preferences.permissionsRequested) { l, p -> l to p },
    ) { availability, scan, devices, connections, (localState, requested) ->
        ScannerUiState(
            availability = availability,
            scanStatus = scan,
            devices = DeviceFilter.apply(
                devices,
                localState.filter,
                localState.sortBySignal,
                scan.isScanning
            ),
            totalDevices = devices.size,
            connectionStates = connections,
            filter = localState.filter,
            sortBySignal = localState.sortBySignal,
            locationServicesOff = repository.locationServicesRequired && !repository.isLocationEnabled(),
            permissionsRequested = requested,
            message = localState.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScannerUiState())

    /** Starts a scan; precondition failures are surfaced as a snackbar message. */
    fun onStartScan() {
        viewModelScope.launch {
            startScan().onFailure { error -> local.update { it.copy(message = error.message) } }
        }
    }

    /** Stops the scan. */
    fun onStopScan() = stopScan()

    /** Toggles between scanning and stopped. */
    fun onToggleScan() {
        if (uiState.value.scanStatus.isScanning) onStopScan() else onStartScan()
    }

    /** Clears the discovered device list. */
    fun onClearResults() = repository.clearScanResults()

    /**
     * Updates the filters.
     *
     * @param transform maps the current filters to new ones.
     */
    fun onFilterChange(transform: (ScanFilterState) -> ScanFilterState) =
        local.update { it.copy(filter = transform(it.filter)) }

    /** Resets all filters. */
    fun onResetFilters() = local.update { it.copy(filter = ScanFilterState()) }

    /** Toggles sorting by signal strength. */
    fun onToggleSort() = local.update { it.copy(sortBySignal = !it.sortBySignal) }

    /**
     * Connects to a device.
     *
     * @param address device MAC address.
     */
    fun onConnect(address: String) {
        viewModelScope.launch {
            connectDevice(address).onFailure { error -> local.update { it.copy(message = error.message) } }
        }
    }

    /**
     * Disconnects from a device.
     *
     * @param address device MAC address.
     */
    fun onDisconnect(address: String) {
        viewModelScope.launch { disconnectDevice(address) }
    }

    /** Records that the permission dialog was shown (for "permanently denied" detection). */
    fun onPermissionsRequested() {
        viewModelScope.launch { preferences.markPermissionsRequested() }
    }

    /**
     * Reports a permission problem to the user.
     *
     * @param text explanation.
     */
    fun onPermissionError(text: String) = local.update { it.copy(message = text) }

    /** Clears the one-shot message after the snackbar has shown it. */
    fun onMessageShown() = local.update { it.copy(message = null) }

    /** Local, screen-only state. */
    private data class LocalState(
        val filter: ScanFilterState = ScanFilterState(),
        val sortBySignal: Boolean = true,
        val message: String? = null,
    )
}
