package com.example.bleexplorer.presentation.terminal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.core.common.ApplicationScope
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.utils.DataFormat
import com.example.bleexplorer.core.utils.PayloadCodec
import com.example.bleexplorer.data.local.DevicePreferences
import com.example.bleexplorer.data.local.LineEnding
import com.example.bleexplorer.data.local.PacketMode
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.data.nordic.SerialChannel
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.domain.repository.BleRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

/** Direction / kind of a terminal line. */
enum class MessageDirection { INCOMING, OUTGOING, INFO, ERROR }

/**
 * One terminal line.
 *
 * @property id stable key for the lazy list.
 * @property direction incoming, outgoing or a status line.
 * @property bytes payload (empty for status lines).
 * @property text status text for INFO/ERROR lines.
 * @property timestamp when the line was produced.
 */
data class TerminalMessage(
    val id: Long,
    val direction: MessageDirection,
    val bytes: ByteArray = ByteArray(0),
    val text: String? = null,
    val timestamp: Instant,
) {
    /**
     * Renders the line in [format].
     *
     * @param format display format.
     * @return text for the UI or export.
     */
    fun render(format: DataFormat): String = text ?: PayloadCodec.decode(bytes, format)

    /** Identity equality on [id]; byte content never changes after creation. */
    override fun equals(other: Any?): Boolean = other is TerminalMessage && other.id == id

    /** Hash of [id]. */
    override fun hashCode(): Int = id.hashCode()
}

/**
 * A selectable characteristic pair for non-NUS devices.
 *
 * @property label human-readable description.
 * @property channel the channel.
 */
data class ChannelOption(val label: String, val channel: SerialChannel)

/**
 * Terminal state.
 *
 * @property address device MAC address.
 * @property deviceName name for the title.
 * @property connectionState connection state.
 * @property channel active channel, `null` until selected.
 * @property channelOptions channels the user can pick (NUS first when present).
 * @property isOpen notifications enabled on the receive characteristic.
 * @property messages lines, oldest first.
 * @property format input/display format.
 * @property lineEnding appended to text sends.
 * @property packetMode packet handling for long messages.
 * @property autoScroll follow new lines.
 * @property mtu negotiated MTU.
 * @property message one-shot snackbar message.
 */
data class TerminalUiState(
    val address: String,
    val deviceName: String? = null,
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val channel: SerialChannel? = null,
    val channelOptions: List<ChannelOption> = emptyList(),
    val isOpen: Boolean = false,
    val messages: List<TerminalMessage> = emptyList(),
    val format: DataFormat = DataFormat.UTF8,
    val lineEnding: LineEnding = LineEnding.NONE,
    val packetMode: PacketMode = PacketMode.SPLIT_BY_MTU,
    val autoScroll: Boolean = true,
    val mtu: Int = 23,
    val message: String? = null,
)

/**
 * ViewModel for the BLE terminal.
 *
 * Automatically uses the Nordic UART Service when the device has it; otherwise lets the user
 * choose any writable + notifiable characteristic pair. Incoming packets are queued from the
 * notification flow and appended to the visible list in batches every [FLUSH_INTERVAL_MS],
 * so a device streaming hundreds of notifications per second costs at most ~20 UI updates
 * per second. The list is capped at [MAX_MESSAGES] lines.
 */
@HiltViewModel(assistedFactory = BleTerminalViewModel.Factory::class)
class BleTerminalViewModel @AssistedInject constructor(
    @Assisted val address: String,
    private val repository: BleRepository,
    private val uart: NordicUartManager,
    private val preferences: DevicePreferences,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    /** Creates the ViewModel for a device. */
    @AssistedFactory
    interface Factory {
        /**
         * @param address device MAC address.
         * @return the ViewModel.
         */
        fun create(address: String): BleTerminalViewModel
    }

    private val ids = AtomicLong()
    private val pending = ConcurrentLinkedQueue<TerminalMessage>()
    private val local = MutableStateFlow(LocalState())
    private var receiveJob: Job? = null

    /** Combined UI state. */
    val uiState: StateFlow<TerminalUiState> =
        combine(repository.connection(address), local) { connection, l ->
            TerminalUiState(
                address = address,
                deviceName = repository.device(address)?.name,
                connectionState = connection.state,
                channel = l.channel,
                channelOptions = channelOptions(connection),
                isOpen = l.channel != null && connection.subscriptions[l.channel.notify] == l.channel.notificationMode,
                messages = l.messages,
                format = l.format,
                lineEnding = l.lineEnding,
                packetMode = l.packetMode,
                autoScroll = l.autoScroll,
                mtu = connection.mtu,
                message = l.message,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TerminalUiState(address))

    init {
        viewModelScope.launch {
            val settings = preferences.current()
            local.update {
                it.copy(
                    format = settings.terminalFormat,
                    lineEnding = settings.lineEnding,
                    packetMode = settings.packetMode
                )
            }
        }
        // Auto-select NUS when the device becomes ready; note disconnections in the log.
        viewModelScope.launch {
            repository.connection(address).map { it.state to it.services }.distinctUntilChanged()
                .collect { (state, services) ->
                    when {
                        state == BleConnectionState.READY && local.value.channel == null ->
                            NordicUartManager.findEndpoints(services)?.let { selectChannel(it) }

                        state.isIdle && local.value.channel != null -> {
                            info("Disconnected", MessageDirection.ERROR)
                            receiveJob?.cancel()
                            local.update { it.copy(channel = null) }
                        }
                    }
                }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flush()
            }
        }
    }

    /**
     * Opens [channel]: enables notifications and starts receiving.
     *
     * @param channel the channel to use.
     */
    fun selectChannel(channel: SerialChannel) {
        viewModelScope.launch {
            local.value.channel?.takeIf { it != channel }?.let { uart.close(address, it) }
            local.update { it.copy(channel = channel) }
            receiveJob?.cancel()
            receiveJob = viewModelScope.launch {
                uart.incoming(address, channel).collect { value ->
                    pending.add(
                        TerminalMessage(
                            ids.incrementAndGet(),
                            MessageDirection.INCOMING,
                            value.value,
                            timestamp = value.timestamp
                        )
                    )
                }
            }
            uart.open(address, channel)
                .onSuccess { info(if (channel.isNordicUart) "Nordic UART Service connected" else "Channel opened") }
                .onFailure {
                    info(
                        "Could not enable notifications: ${it.message}",
                        MessageDirection.ERROR
                    )
                }
        }
    }

    /**
     * Encodes and sends [input] using the current format, line ending and packet mode.
     *
     * @param input text typed by the user.
     * @return `false` if the input cannot be sent as it is, which has been explained to the user.
     */
    fun send(input: String): Boolean {
        val channel = local.value.channel ?: run {
            info("Select a channel first", MessageDirection.ERROR)
            return false
        }
        val format = local.value.format
        val encoded = PayloadCodec.encode(input, format).getOrElse {
            message(it.message)
            return false
        }
        val payload =
            if (format == DataFormat.HEX) encoded else encoded + local.value.lineEnding.bytes
        viewModelScope.launch {
            uart.send(address, channel, payload, local.value.packetMode)
                .onSuccess { packets ->
                    pending.add(
                        TerminalMessage(
                            ids.incrementAndGet(),
                            MessageDirection.OUTGOING,
                            payload,
                            timestamp = Instant.now()
                        )
                    )
                    if (packets > 1) info("Sent in $packets packets")
                }
                .onFailure { info("Send failed: ${it.message}", MessageDirection.ERROR) }
        }
        return true
    }

    /**
     * Changes the input/display format.
     *
     * @param format new format.
     */
    fun setFormat(format: DataFormat) = local.update { it.copy(format = format) }

    /**
     * Changes the line ending.
     *
     * @param ending new line ending.
     */
    fun setLineEnding(ending: LineEnding) = local.update { it.copy(lineEnding = ending) }

    /**
     * Changes the packet mode.
     *
     * @param mode new mode.
     */
    fun setPacketMode(mode: PacketMode) = local.update { it.copy(packetMode = mode) }

    /** Toggles auto-scroll. */
    fun toggleAutoScroll() = local.update { it.copy(autoScroll = !it.autoScroll) }

    /** Removes all lines. */
    fun clear() {
        pending.clear()
        local.update { it.copy(messages = emptyList()) }
    }

    /**
     * Formats the whole log for export.
     *
     * @return one line per message: timestamp, direction marker, payload.
     */
    fun exportText(): String {
        val format = local.value.format
        return local.value.messages.joinToString("\n") { m ->
            val marker = when (m.direction) {
                MessageDirection.INCOMING -> "<"
                MessageDirection.OUTGOING -> ">"
                MessageDirection.INFO -> "i"
                MessageDirection.ERROR -> "!"
            }
            "${m.timestamp} $marker ${m.render(format)}"
        }
    }

    /**
     * Shows a status message.
     *
     * @param text message.
     */
    fun message(text: String?) = local.update { it.copy(message = text) }

    /** Clears the one-shot message. */
    fun onMessageShown() = message(null)

    /** Disables notifications when the terminal closes for good. */
    override fun onCleared() {
        val channel = local.value.channel ?: return
        // viewModelScope is already cancelled here, so the CCCD write runs in the app scope.
        appScope.launch { uart.close(address, channel) }
    }

    /** Builds selectable channels: NUS first, then every writable × notifiable pair. */
    private fun channelOptions(connection: DeviceConnection): List<ChannelOption> {
        val services = connection.services
        val nus = NordicUartManager.findEndpoints(services)
            ?.let { ChannelOption("Nordic UART Service", it) }
        val writable =
            services.flatMap { s -> s.characteristics.filter { it.supportedWriteTypes.isNotEmpty() } }
        val notifiable =
            services.flatMap { s -> s.characteristics.filter { it.canNotify || it.canIndicate } }
        val short = BleConstants.abbreviate((writable + notifiable).map { it.uuid })
        fun label(c: BleCharacteristic) =
            UuidNameResolver.characteristicName(c.uuid) ?: short.getValue(c.uuid)

        val generic = writable.flatMap { w ->
            notifiable.mapNotNull { n ->
                NordicUartManager.channelFor(w, n)
                    ?.let { ChannelOption("${label(w)} → ${label(n)}", it) }
            }
        }
            .filter { option -> nus == null || option.channel.write != nus.channel.write || option.channel.notify != nus.channel.notify }
        return listOfNotNull(nus) + generic
    }

    /** Appends a status line. */
    private fun info(text: String, direction: MessageDirection = MessageDirection.INFO) {
        pending.add(
            TerminalMessage(
                ids.incrementAndGet(),
                direction,
                text = text,
                timestamp = Instant.now()
            )
        )
    }

    /** Moves pending lines into state in one update. */
    private fun flush() {
        if (pending.isEmpty()) return
        val batch = generateSequence { pending.poll() }.toList()
        local.update { it.copy(messages = (it.messages + batch).takeLast(MAX_MESSAGES)) }
    }

    /** Screen-local state. */
    private data class LocalState(
        val channel: SerialChannel? = null,
        val messages: List<TerminalMessage> = emptyList(),
        val format: DataFormat = DataFormat.UTF8,
        val lineEnding: LineEnding = LineEnding.NONE,
        val packetMode: PacketMode = PacketMode.SPLIT_BY_MTU,
        val autoScroll: Boolean = true,
        val message: String? = null,
    )

    private companion object {
        const val FLUSH_INTERVAL_MS = 50L
        const val MAX_MESSAGES = 2_000
    }
}
