package com.example.bleexplorer.presentation.gatt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.extensions.sizeInWords
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.domain.usecase.DiscoverServicesUseCase
import com.example.bleexplorer.domain.usecase.ReadCharacteristicUseCase
import com.example.bleexplorer.domain.usecase.SubscribeNotificationsUseCase
import com.example.bleexplorer.domain.usecase.WriteCharacteristicUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Identifies an expandable service section; UUID plus instance handles duplicate services.
 *
 * @receiver the service.
 * @return a stable key string.
 */
fun BleService.key(): String = "$uuid#$instanceId"

/**
 * State of the GATT explorer.
 *
 * @property address device MAC address.
 * @property connectionState connection state.
 * @property services discovered services.
 * @property mtu negotiated MTU (for write limits).
 * @property expandedServices keys of expanded service sections.
 * @property subscriptions CCCD state confirmed by the device.
 * @property latestValues last value per characteristic.
 * @property history recent notification/indication values per characteristic (newest first).
 * @property formats display format per characteristic.
 * @property busy characteristics with an operation in flight.
 * @property descriptorValues last read value per descriptor.
 * @property message one-shot snackbar message.
 */
data class GattUiState(
    val address: String = "",
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val services: List<BleService> = emptyList(),
    val mtu: Int = 23,
    val expandedServices: Set<String> = emptySet(),
    val subscriptions: Map<CharacteristicRef, NotificationMode> = emptyMap(),
    val latestValues: Map<CharacteristicRef, CharacteristicValue> = emptyMap(),
    val history: Map<CharacteristicRef, List<CharacteristicValue>> = emptyMap(),
    val formats: Map<CharacteristicRef, DataFormat> = emptyMap(),
    val busy: Set<CharacteristicRef> = emptySet(),
    val descriptorValues: Map<Pair<CharacteristicRef, UUID>, ByteArray> = emptyMap(),
    val message: String? = null,
)

/**
 * ViewModel for GATT exploration on one device.
 *
 * Every operation is delegated to use cases (which go through the per-connection GATT
 * queue), so the UI can fire reads/writes freely without overlapping procedures. Incoming
 * notifications are batched and published at most every [HISTORY_FLUSH_MS] to avoid
 * recomposing on every packet.
 */
@HiltViewModel(assistedFactory = GattExplorerViewModel.Factory::class)
class GattExplorerViewModel @AssistedInject constructor(
    @Assisted val address: String,
    private val repository: BleRepository,
    private val discoverServices: DiscoverServicesUseCase,
    private val readCharacteristic: ReadCharacteristicUseCase,
    private val writeCharacteristic: WriteCharacteristicUseCase,
    private val subscribeNotifications: SubscribeNotificationsUseCase,
) : ViewModel() {

    /** Creates the ViewModel for a specific device address. */
    @AssistedFactory
    interface Factory {
        /**
         * @param address device MAC address.
         * @return the ViewModel.
         */
        fun create(address: String): GattExplorerViewModel
    }

    private val local = MutableStateFlow(LocalState())
    private val incoming = ConcurrentLinkedQueue<CharacteristicValue>()

    /** Combined UI state. */
    val uiState: StateFlow<GattUiState> =
        combine(repository.connection(address), local) { connection, l ->
            GattUiState(
                address = address,
                connectionState = connection.state,
                services = connection.services,
                mtu = connection.mtu,
                expandedServices = l.expanded,
                subscriptions = connection.subscriptions,
                latestValues = connection.latestValues,
                history = l.history,
                formats = l.formats,
                busy = l.busy,
                descriptorValues = l.descriptorValues,
                message = l.message,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            GattUiState(address = address)
        )

    init {
        viewModelScope.launch {
            repository.notifications(address).collect { incoming.add(it) }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(HISTORY_FLUSH_MS)
                flushIncoming()
            }
        }
    }

    /**
     * Expands or collapses a service section.
     *
     * @param key the service key from [BleService.key].
     */
    fun onToggleService(key: String) = local.update {
        it.copy(expanded = if (key in it.expanded) it.expanded - key else it.expanded + key)
    }

    /**
     * Reads a characteristic.
     *
     * @param ref the characteristic.
     */
    fun onRead(ref: CharacteristicRef) = runOp(ref) {
        readCharacteristic(address, ref).onSuccess { message("Read ${it.sizeInWords()}") }
    }

    /**
     * Encodes and writes user input.
     *
     * @param ref the characteristic.
     * @param input text typed by the user.
     * @param format input format.
     * @param writeType with or without response.
     */
    fun onWrite(ref: CharacteristicRef, input: String, format: DataFormat, writeType: WriteType) =
        runOp(ref) {
            writeCharacteristic(
                address,
                ref,
                input,
                format,
                writeType
            ).onSuccess { message("Wrote ${it.sizeInWords()}") }
        }

    /**
     * Changes notification/indication state.
     *
     * @param ref the characteristic.
     * @param mode desired mode.
     */
    fun onSetNotification(ref: CharacteristicRef, mode: NotificationMode) = runOp(ref) {
        subscribeNotifications(address, ref, mode).onSuccess {
            message(
                when (mode) {
                    NotificationMode.NOTIFY -> "Notifications enabled"
                    NotificationMode.INDICATE -> "Indications enabled"
                    NotificationMode.DISABLED -> "Subscription disabled"
                },
            )
        }
    }

    /**
     * Reads a descriptor value.
     *
     * @param ref owning characteristic.
     * @param descriptor descriptor UUID.
     */
    fun onReadDescriptor(ref: CharacteristicRef, descriptor: UUID) = runOp(ref) {
        repository.readDescriptor(address, ref, descriptor).onSuccess { value ->
            local.update { it.copy(descriptorValues = it.descriptorValues + ((ref to descriptor) to value)) }
        }
    }

    /**
     * Changes how a characteristic's values are displayed.
     *
     * @param ref the characteristic.
     * @param format display format.
     */
    fun onFormatChange(ref: CharacteristicRef, format: DataFormat) =
        local.update { it.copy(formats = it.formats + (ref to format)) }

    /** Clears the notification history of a characteristic. */
    fun onClearHistory(ref: CharacteristicRef) =
        local.update { it.copy(history = it.history - ref) }

    /** Re-runs service discovery. */
    fun onRefreshServices() {
        viewModelScope.launch {
            discoverServices(address)
                .onSuccess { message("Found ${it.size} services") }
                .onFailure { message(it.message ?: "Service discovery failed") }
        }
    }

    /** Clears the one-shot message. */
    fun onMessageShown() = local.update { it.copy(message = null) }

    /**
     * Validates input for the write dialog without sending anything.
     *
     * @return an error message, or `null` when the input is valid.
     */
    fun validateInput(input: String, format: DataFormat): String? =
        PayloadCodec.encode(input, format).exceptionOrNull()?.message

    /**
     * Marks [ref] busy while [block] runs and turns failures into a message.
     *
     * @param ref characteristic being operated on.
     * @param block the operation; returns a [Result] whose failure is reported.
     */
    private fun runOp(ref: CharacteristicRef, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            local.update { it.copy(busy = it.busy + ref) }
            block().onFailure { message(it.message ?: "Operation failed") }
            local.update { it.copy(busy = it.busy - ref) }
        }
    }

    /** Moves queued notifications into [LocalState.history] in one state update. */
    private fun flushIncoming() {
        if (incoming.isEmpty()) return
        val batch = generateSequence { incoming.poll() }.toList()
        local.update { state ->
            val history = state.history.toMutableMap()
            batch.groupBy { it.ref }.forEach { (ref, values) ->
                history[ref] = (values.asReversed() + history[ref].orEmpty()).take(HISTORY_SIZE)
            }
            state.copy(history = history)
        }
    }

    /** Posts a snackbar message. */
    private fun message(text: String) = local.update { it.copy(message = text) }

    /** Screen-local state. */
    private data class LocalState(
        val expanded: Set<String> = emptySet(),
        val history: Map<CharacteristicRef, List<CharacteristicValue>> = emptyMap(),
        val formats: Map<CharacteristicRef, DataFormat> = emptyMap(),
        val busy: Set<CharacteristicRef> = emptySet(),
        val descriptorValues: Map<Pair<CharacteristicRef, UUID>, ByteArray> = emptyMap(),
        val message: String? = null,
    )

    private companion object {
        const val HISTORY_FLUSH_MS = 100L
        const val HISTORY_SIZE = 20
    }
}
