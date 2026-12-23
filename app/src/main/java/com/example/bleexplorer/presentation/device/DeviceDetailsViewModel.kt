package com.example.bleexplorer.presentation.device

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.bluetooth.BluetoothStateMonitor
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.nordic.DeviceInformation
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.data.nordic.NordicCapabilities
import com.example.bleexplorer.data.nordic.NordicDfuManager
import com.example.bleexplorer.data.nordic.NordicServiceManager
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.domain.usecase.ConnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.DisconnectDeviceUseCase
import com.example.bleexplorer.domain.usecase.ReadRssiUseCase
import com.example.bleexplorer.domain.usecase.RequestMtuUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the device details pane.
 *
 * @property address device MAC address.
 * @property device last scan snapshot (name, advertisement), `null` if never scanned.
 * @property connection live connection state.
 * @property bondState current bond state.
 * @property rssiPolling periodic RSSI reads active.
 * @property nordic Nordic capabilities found in the GATT database.
 * @property deviceInformation values read from the Device Information Service.
 * @property dfu firmware update state for this device.
 * @property message one-shot snackbar message.
 */
data class DeviceDetailsUiState(
    val address: String,
    val device: BleDevice? = null,
    val connection: DeviceConnection = DeviceConnection(address),
    val bondState: BondState = BondState.NONE,
    val rssiPolling: Boolean = false,
    val nordic: NordicCapabilities = NordicCapabilities(),
    val deviceInformation: DeviceInformation? = null,
    val dfu: DfuState = DfuState.Idle,
    val message: String? = null,
) {
    /** Name for the title bar. */
    val title: String get() = device?.displayName ?: address
}

/**
 * ViewModel for connection management and device-level operations (RSSI, MTU, priority,
 * bonding, Nordic DFU) of one device.
 */
@HiltViewModel(assistedFactory = DeviceDetailsViewModel.Factory::class)
class DeviceDetailsViewModel @AssistedInject constructor(
    @Assisted val address: String,
    private val repository: BleRepository,
    private val stateMonitor: BluetoothStateMonitor,
    private val preferences: DevicePreferences,
    private val connectDevice: ConnectDeviceUseCase,
    private val disconnectDevice: DisconnectDeviceUseCase,
    private val readRssi: ReadRssiUseCase,
    private val requestMtu: RequestMtuUseCase,
    private val nordicServices: NordicServiceManager,
    private val dfuManager: NordicDfuManager,
) : ViewModel() {

    /** Creates the ViewModel for a device address. */
    @AssistedFactory
    interface Factory {
        /**
         * @param address device MAC address.
         * @return the ViewModel.
         */
        fun create(address: String): DeviceDetailsViewModel
    }

    private val local = MutableStateFlow(LocalState(bondState = stateMonitor.bondState(address)))

    /** Combined UI state. */
    val uiState: StateFlow<DeviceDetailsUiState> = combine(
        repository.connection(address),
        repository.discoveredDevices.map { list -> list.firstOrNull { it.address == address } },
        local,
        dfuManager.state,
    ) { connection, device, l, dfu ->
        DeviceDetailsUiState(
            address = address,
            device = device ?: repository.device(address),
            connection = connection,
            bondState = l.bondState,
            rssiPolling = l.rssiPolling && connection.state == com.example.bleexplorer.data.model.BleConnectionState.READY,
            nordic = nordicServices.capabilities(connection.services),
            deviceInformation = l.deviceInformation,
            dfu = dfu.takeIf { it.belongsTo(address) } ?: DfuState.Idle,
            message = l.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeviceDetailsUiState(address))

    init {
        viewModelScope.launch {
            stateMonitor.bondEvents.filter { it.first == address }.collect { (_, bond) ->
                local.update { it.copy(bondState = bond) }
                if (bond == BondState.BONDED) message("Bonded")
            }
        }
    }

    /** Connects (or reconnects) using the saved connection settings. */
    fun onConnect() {
        viewModelScope.launch { connectDevice(address).onFailure { message(it.message) } }
    }

    /** Disconnects. */
    fun onDisconnect() {
        viewModelScope.launch { disconnectDevice(address).onFailure { message(it.message) } }
    }

    /** Reads RSSI once. */
    fun onReadRssi() {
        viewModelScope.launch { readRssi(address).onFailure { message(it.message) } }
    }

    /** Toggles periodic RSSI reads at the configured interval. */
    fun onToggleRssiPolling() {
        viewModelScope.launch {
            val enable = !local.value.rssiPolling
            repository.setRssiPolling(
                address,
                if (enable) preferences.current().rssiPollingMillis else null
            )
            local.update { it.copy(rssiPolling = enable) }
        }
    }

    /**
     * Requests an MTU.
     *
     * @param mtu desired MTU.
     */
    fun onRequestMtu(mtu: Int) {
        viewModelScope.launch {
            requestMtu(address, mtu)
                .onSuccess { agreed -> message(if (agreed < mtu) "Device agreed to MTU $agreed (requested $mtu)" else "MTU set to $agreed") }
                .onFailure { message("MTU negotiation failed: ${it.message}") }
        }
    }

    /**
     * Requests a connection priority.
     *
     * @param priority desired priority.
     */
    fun onSetPriority(priority: ConnectionPriority) {
        viewModelScope.launch {
            repository.requestConnectionPriority(address, priority)
                .onSuccess { message("Requested ${priority.label} priority") }
                .onFailure { message("Priority request failed: ${it.message}") }
        }
    }

    /** Starts Android pairing; the system shows its own dialog. */
    fun onPair() {
        repository.createBond(address).onFailure { message("Android refused to start pairing") }
    }

    /** Reads the Device Information Service. */
    fun onReadDeviceInformation() {
        viewModelScope.launch {
            val info =
                nordicServices.readDeviceInformation(address, uiState.value.connection.services)
            if (info == null) message("Device Information Service not found") else local.update {
                it.copy(
                    deviceInformation = info
                )
            }
        }
    }

    /**
     * Starts a Nordic DFU with a user-selected package.
     *
     * @param zip content URI of the DFU `.zip`.
     */
    fun onStartDfu(zip: Uri) {
        viewModelScope.launch { dfuManager.start(address, uiState.value.device?.name, zip) }
    }

    /** Aborts the running DFU. */
    fun onAbortDfu() = dfuManager.abort()

    /** Clears a finished DFU result. */
    fun onDismissDfu() = dfuManager.reset()

    /** Clears the one-shot message. */
    fun onMessageShown() = local.update { it.copy(message = null) }

    /** Stops RSSI polling when the screen goes away for good. */
    override fun onCleared() {
        if (local.value.rssiPolling) repository.setRssiPolling(address, null)
    }

    /** Posts a snackbar message. */
    private fun message(text: String?) =
        local.update { it.copy(message = text ?: "Operation failed") }

    /** Whether a DFU state concerns [address]. */
    private fun DfuState.belongsTo(address: String): Boolean = when (this) {
        DfuState.Idle -> true
        is DfuState.Running -> this.address == address
        is DfuState.Completed -> this.address == address
        is DfuState.Aborted -> this.address == address
        is DfuState.Failed -> this.address == address
    }

    /** Screen-local state. */
    private data class LocalState(
        val bondState: BondState,
        val rssiPolling: Boolean = false,
        val deviceInformation: DeviceInformation? = null,
        val message: String? = null,
    )
}
