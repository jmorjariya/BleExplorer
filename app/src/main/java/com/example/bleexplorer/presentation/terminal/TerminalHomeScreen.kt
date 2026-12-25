package com.example.bleexplorer.presentation.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.ui.components.AppCard
import com.example.bleexplorer.ui.components.AppScaffold
import com.example.bleexplorer.ui.components.CenteredScreen
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.DeviceAvatar
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.components.Tag
import com.example.bleexplorer.ui.components.TagTone
import com.example.bleexplorer.ui.components.screenPadding
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.animatedItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * A connected device offered on the terminal start page.
 *
 * @property address MAC address.
 * @property name advertised name, if known.
 * @property hasNus whether the Nordic UART Service is present.
 */
data class ConnectedDevice(val address: String, val name: String?, val hasNus: Boolean)

/** Lists READY connections for the terminal tab. */
@HiltViewModel
class TerminalHomeViewModel @Inject constructor(repository: BleRepository) : ViewModel() {
    /** READY devices, NUS devices first. */
    val devices: StateFlow<List<ConnectedDevice>> = repository.connections.map { all ->
        all.values.filter { it.state == BleConnectionState.READY }.map { connection ->
            ConnectedDevice(
                address = connection.address,
                name = repository.device(connection.address)?.name,
                hasNus = NordicUartManager.findEndpoints(connection.services) != null,
            )
        }.sortedByDescending { it.hasNus }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/**
 * Terminal tab landing page: choose which connected device to talk to.
 *
 * @param onOpen opens the terminal for a device.
 */
@Composable
fun TerminalHomeScreen(onOpen: (String) -> Unit) {
    val viewModel = hiltViewModel<TerminalHomeViewModel>()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    AppScaffold(title = { Text("BLE Terminal") }, scrollState = listState) { padding ->
        TerminalHomeContent(devices, onOpen, listState = listState, bars = padding)
    }
}

/**
 * Stateless list of connected devices, used by [TerminalHomeScreen] and UI tests.
 *
 * @param devices connected devices.
 * @param onOpen opens the terminal for a device.
 * @param modifier layout modifier.
 * @param listState scroll state.
 * @param bars space taken up by bars, which content scrolls under.
 */
@Composable
fun TerminalHomeContent(
    devices: List<ConnectedDevice>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bars: PaddingValues = PaddingValues(),
) {
    if (devices.isEmpty()) {
        CenteredScreen(modifier.padding(bars)) {
            EmptyState(
                Icons.Filled.Terminal,
                "No connected devices",
                "Connect to a device from the Devices tab, then open its terminal here."
            )
        }
        return
    }
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        contentPadding = screenPadding(bars),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(devices, key = { it.address }) { device ->
            ConnectedDeviceCard(device, onClick = { onOpen(device.address) }, animatedItem())
        }
    }
}

/**
 * Card that opens the terminal of one device.
 *
 * @param device the device.
 * @param onClick opens its terminal.
 * @param modifier layout modifier.
 */
@Composable
private fun ConnectedDeviceCard(
    device: ConnectedDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = if (device.hasNus) AdvertisedDeviceType.NORDIC_UART else AdvertisedDeviceType.UNKNOWN
    AppCard(modifier, onClick = onClick) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DeviceAvatar(type, BleConnectionState.READY)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    device.name ?: BleDevice.UNKNOWN_NAME,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    device.address,
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ConnectionStatusIndicator(BleConnectionState.READY)
                    if (device.hasNus) {
                        Tag("Nordic UART", tone = TagTone.TERTIARY)
                    } else {
                        Tag("Generic characteristics", tone = TagTone.NEUTRAL)
                    }
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
