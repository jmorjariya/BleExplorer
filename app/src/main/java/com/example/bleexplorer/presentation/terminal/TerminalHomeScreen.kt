package com.example.bleexplorer.presentation.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.domain.repository.BleRepository
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.EmptyState
import com.example.bleexplorer.ui.theme.MonoTextStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalHomeScreen(onOpen: (String) -> Unit) {
    val viewModel = hiltViewModel<TerminalHomeViewModel>()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("BLE Terminal") }) }) { padding ->
        if (devices.isEmpty()) {
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(), contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    Icons.Filled.Terminal,
                    "No connected devices",
                    "Connect to a device from the Devices tab, then open its terminal here."
                )
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(devices, key = { it.address }) { device ->
                Card(onClick = { onOpen(device.address) }, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            device.name ?: "Unknown device",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(device.address, style = MonoTextStyle)
                        Text(
                            if (device.hasNus) "Nordic UART Service available" else "Generic characteristics",
                            style = MaterialTheme.typography.bodySmall
                        )
                        ConnectionStatusIndicator(BleConnectionState.READY)
                    }
                }
            }
        }
    }
}
