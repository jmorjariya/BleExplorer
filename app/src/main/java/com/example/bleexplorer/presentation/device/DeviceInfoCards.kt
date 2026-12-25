package com.example.bleexplorer.presentation.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.extensions.toHexString
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.data.nordic.NordicCapabilities
import com.example.bleexplorer.data.nordic.NordicUartManager
import com.example.bleexplorer.data.nordic.UuidNameResolver
import com.example.bleexplorer.ui.components.BusyIndicator
import com.example.bleexplorer.ui.components.ButtonLabel
import com.example.bleexplorer.ui.components.FactRow
import com.example.bleexplorer.ui.components.SectionCard
import com.example.bleexplorer.ui.components.Tag
import com.example.bleexplorer.ui.components.TagTone
import com.example.bleexplorer.ui.theme.LocalReducedMotion
import com.example.bleexplorer.ui.theme.tabularNumbers

/**
 * Parsed advertisement contents.
 *
 * @param device scanned device.
 * @param modifier layout modifier.
 */
@Composable
internal fun AdvertisementCard(device: BleDevice, modifier: Modifier = Modifier) {
    val adv = device.advertisement
    SectionCard("Advertisement", Icons.Filled.Sensors, modifier) {
        FactRow("Type", adv.deviceType.label)
        adv.nordicEvidence?.let { FactRow("Nordic", it) }
        FactRow("Connectable", if (device.isConnectable) "Yes" else "No")
        FactRow("Packets", "${device.advertisementCount}")
        adv.txPowerLevel?.let { FactRow("TX power", "$it dBm") }
        adv.flags?.let { FactRow("Flags", "0x%02X".format(it), mono = true) }
        adv.appearance?.let { FactRow("Appearance", "0x%04X".format(it), mono = true) }
        adv.serviceUuids.forEach { uuid ->
            val name = UuidNameResolver.serviceName(uuid)
            FactRow("Service", listOfNotNull(name, BleConstants.format(uuid)).joinToString(" "), mono = true)
        }
        adv.manufacturerData.forEach { (company, data) ->
            val name = UuidNameResolver.companyName(company) ?: "0x%04X".format(company)
            FactRow("Manufacturer", "$name: ${data.toHexString()}", mono = true)
        }
        adv.serviceData.forEach { (uuid, data) ->
            FactRow("Service data", "${BleConstants.format(uuid)}: ${data.toHexString()}", mono = true)
        }
    }
}

/**
 * Nordic capabilities, Device Information and the DFU workflow.
 *
 * DFU is only offered for Nordic Secure/Legacy DFU targets. Devices exposing SMP (MCUboot,
 * nRF Connect SDK) are told explicitly that this app does not update them.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
internal fun NordicCard(
    state: DeviceDetailsUiState,
    actions: DeviceActions,
    modifier: Modifier = Modifier,
) {
    val caps = state.nordic
    SectionCard("Nordic features", Icons.Filled.Memory, modifier) {
        CapabilityTags(caps)
        if (caps.hasDeviceInformation) {
            state.deviceInformation?.entries?.forEach { (name, value) -> FactRow(name, value) }
            FilledTonalButton(onClick = actions.onReadDeviceInformation) {
                Text("Read device information")
            }
        }
        if (caps.hasSmp && !caps.supportsNordicDfu) {
            Text(
                "This device uses SMP (MCUboot / nRF Connect SDK) for firmware updates. SMP updates are not implemented in this app.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        DfuSection(state.dfu, available = caps.supportsNordicDfu, actions)
    }
}

/**
 * One tag per Nordic capability found on the device.
 *
 * @param caps detected capabilities.
 */
@Composable
private fun CapabilityTags(caps: NordicCapabilities) {
    val labels = listOfNotNull(
        "UART (NUS)".takeIf { caps.hasUart },
        "Secure DFU".takeIf { caps.hasSecureDfu },
        "Buttonless DFU".takeIf { caps.hasButtonlessDfu },
        "Legacy DFU".takeIf { caps.hasLegacyDfu },
        "LED Button".takeIf { caps.hasLedButton },
        "Thingy".takeIf { caps.hasThingy },
        "SMP / MCUboot".takeIf { caps.hasSmp },
        "Device Information".takeIf { caps.hasDeviceInformation },
    )
    if (labels.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEach { Tag(it, tone = TagTone.TERTIARY) }
    }
}

/**
 * DFU controls and progress.
 *
 * @param state DFU state for this device.
 * @param available whether the device exposes a Nordic DFU service.
 * @param actions user actions.
 */
@Composable
private fun DfuSection(state: DfuState, available: Boolean, actions: DeviceActions) {
    when (state) {
        DfuState.Idle -> if (available) {
            Text(
                "Firmware update (Nordic DFU): select a DFU .zip package created with nrfutil.",
                style = MaterialTheme.typography.bodySmall,
            )
            FilledTonalButton(onClick = actions.onSelectFirmware) {
                ButtonLabel(Icons.Filled.SystemUpdateAlt, "Select firmware…")
            }
        }

        is DfuState.Running -> {
            DfuProgress(state)
            OutlinedButton(onClick = actions.onAbortDfu) { Text("Abort") }
        }

        is DfuState.Completed -> DfuResult(
            "Firmware updated. The device restarted with the new firmware; reconnect to use it.",
            actions.onDismissDfu,
        )

        is DfuState.Aborted -> DfuResult(
            "Update aborted. The device may stay in bootloader mode until updated.",
            actions.onDismissDfu,
        )

        is DfuState.Failed -> DfuResult("Update failed: ${state.message}", actions.onDismissDfu)
    }
}

/**
 * Stage, percentage, bar and speed of a running update.
 *
 * @param state the running update.
 */
@Composable
private fun DfuProgress(state: DfuState.Running) {
    val part = if (state.totalParts > 1) " (part ${state.part}/${state.totalParts})" else ""
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            state.stage + part,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        state.percent?.let {
            Text("$it%", style = MaterialTheme.typography.titleLarge.tabularNumbers())
        }
    }
    val percent = state.percent
    if (percent == null) {
        BusyIndicator(Modifier.fillMaxWidth())
        return
    }
    val progress = { percent / 100f }
    if (LocalReducedMotion.current) {
        LinearProgressIndicator(progress, Modifier.fillMaxWidth())
    } else {
        LinearWavyProgressIndicator(progress, Modifier.fillMaxWidth())
    }
    Text(
        "%.1f kB/s".format(state.speedKbps),
        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Final DFU message with a dismiss action.
 *
 * @param text result description.
 * @param onDismiss clears the result.
 */
@Composable
private fun DfuResult(text: String, onDismiss: () -> Unit) {
    Text(text)
    TextButton(onClick = onDismiss) { Text("OK") }
}

/**
 * Heading for the GATT list with shortcuts to the explorer and terminal.
 *
 * @param services discovered services.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
internal fun ServicesHeader(
    services: List<BleService>,
    actions: DeviceActions,
    modifier: Modifier = Modifier,
) {
    val canReceive =
        services.any { service -> service.characteristics.any { it.canNotify || it.canIndicate } }
    val hasNus = NordicUartManager.findEndpoints(services) != null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "GATT services (${services.size})",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canReceive) {
                Button(onClick = actions.onOpenTerminal) {
                    ButtonLabel(Icons.Filled.Terminal, if (hasNus) "UART terminal" else "Terminal")
                }
            }
            OutlinedButton(onClick = actions.onOpenGatt) {
                ButtonLabel(Icons.Filled.AccountTree, "Full-screen explorer")
            }
        }
    }
}
