package com.example.bleexplorer.presentation.device

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.ui.components.ButtonLabel
import com.example.bleexplorer.ui.components.ChoiceRow
import com.example.bleexplorer.ui.components.ConnectionLink
import com.example.bleexplorer.ui.components.ConnectionStatusIndicator
import com.example.bleexplorer.ui.components.FactRow
import com.example.bleexplorer.ui.components.HeroCard
import com.example.bleexplorer.ui.components.SectionCard
import com.example.bleexplorer.ui.components.SignalGauge
import com.example.bleexplorer.ui.components.SwitchRow
import com.example.bleexplorer.ui.theme.HeroColors
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.pressScale

/** Digits in the largest MTU, 517. */
private const val MTU_DIGITS = 3

/** Opacity of a hero button that cannot be used right now. */
private const val DISABLED_ALPHA = 0.5f

/**
 * Animated link between phone and device with the connection status and the main action.
 *
 * @param state UI state.
 * @param actions user actions.
 */
@Composable
internal fun ConnectionCard(state: DeviceDetailsUiState, actions: DeviceActions) {
    val connection = state.connection
    HeroCard { hero ->
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ConnectionLink(
                type = state.device?.advertisement?.deviceType ?: AdvertisedDeviceType.UNKNOWN,
                state = connection.state,
                color = hero.content,
                accent = hero.accent,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            ConnectionStatusIndicator(connection.state, color = hero.content)
            Text(state.address, style = MonoTextStyle)
            if (connection.reconnectAttempt > 0) {
                Text(
                    "Auto-reconnect attempt ${connection.reconnectAttempt}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            connection.errorMessage?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            ConnectionButton(connection.state, hero, actions)
            BondRow(state.bondState, hero, actions.onPair)
        }
    }
}

/**
 * Connects or disconnects. One button that morphs between a filled and an outlined look, so
 * the action stays in place while the connection changes.
 *
 * @param state connection state.
 * @param hero colours of the card behind it.
 * @param actions user actions.
 */
@Composable
private fun ConnectionButton(state: BleConnectionState, hero: HeroColors, actions: DeviceActions) {
    val (icon, label) = when (state) {
        BleConnectionState.DISCONNECTED -> Icons.Filled.Link to "Connect"
        BleConnectionState.ERROR -> Icons.Filled.Refresh to "Reconnect"
        BleConnectionState.CONNECTING -> Icons.Filled.Close to "Cancel"
        else -> Icons.Filled.LinkOff to "Disconnect"
    }
    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val container by animateColorAsState(
        if (state.isIdle) hero.content else hero.content.copy(alpha = 0f),
        colorSpec,
        label = "buttonContainer",
    )
    val content by animateColorAsState(
        if (state.isIdle) hero.gradient.first() else hero.content,
        colorSpec,
        label = "buttonContent",
    )
    val interactions = remember { MutableInteractionSource() }
    Button(
        modifier = Modifier.pressScale(interactions),
        interactionSource = interactions,
        onClick = if (state.isIdle) actions.onConnect else actions.onDisconnect,
        enabled = state != BleConnectionState.DISCONNECTING,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = hero.content.copy(alpha = DISABLED_ALPHA),
        ),
        border = BorderStroke(1.dp, hero.content),
    ) { ButtonLabel(icon, label) }
}

/**
 * Bond state, with a pairing button when there is no bond yet.
 *
 * @param state bond state.
 * @param hero colours of the card behind it.
 * @param onPair starts pairing.
 */
@Composable
private fun BondRow(state: BondState, hero: HeroColors, onPair: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(state.label, style = MaterialTheme.typography.bodyMedium)
        if (state == BondState.NONE) {
            TextButton(
                onClick = onPair,
                colors = ButtonDefaults.textButtonColors(contentColor = hero.content),
            ) { Text("Pair") }
        }
    }
}

/**
 * Advertised or link RSSI with single and periodic reads.
 *
 * @param state UI state.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
internal fun SignalCard(
    state: DeviceDetailsUiState,
    actions: DeviceActions,
    modifier: Modifier = Modifier,
) {
    val linkRssi = state.connection.rssi
    val rssi = linkRssi ?: state.device?.rssi
    SectionCard("Signal", Icons.Filled.SignalCellularAlt, modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            rssi?.let { SignalGauge(it) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        rssi == null -> "No RSSI yet"
                        linkRssi != null -> "Read from the connected link"
                        else -> "From the last advertisement"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.connection.state == BleConnectionState.READY) {
                    FilledTonalButton(onClick = actions.onReadRssi) { Text("Read RSSI") }
                    SwitchRow(
                        "Periodic",
                        checked = state.rssiPolling,
                        onChange = { actions.onToggleRssiPolling() },
                    )
                }
            }
        }
    }
}

/**
 * MTU negotiation, usable payload sizes and connection priority.
 *
 * @param connection connection to configure.
 * @param actions user actions.
 * @param modifier layout modifier.
 */
@Composable
internal fun LinkParametersCard(
    connection: DeviceConnection,
    actions: DeviceActions,
    modifier: Modifier = Modifier,
) {
    val mtu = connection.mtu
    val requested = connection.requestedMtu?.let { " (requested $it)" }.orEmpty()
    SectionCard("Link parameters", Icons.Filled.Speed, modifier) {
        FactRow("Negotiated MTU", "$mtu$requested")
        FactRow(
            "Per packet",
            "${PayloadLimits.packetPayload(mtu)} bytes (write without response, notifications)",
        )
        FactRow(
            "Write with response",
            "Up to ${PayloadLimits.MAX_ATTRIBUTE_LENGTH} bytes (long write)",
        )
        MtuRequest(actions.onRequestMtu)
        Text("Connection priority", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(
            ConnectionPriority.entries,
            connection.connectionPriority,
            { it.label.substringBefore(" (") },
            onSelect = actions.onSetPriority,
        )
    }
}

/**
 * Number field and button to ask the device for another MTU.
 *
 * @param onRequest called with the typed MTU.
 */
@Composable
private fun MtuRequest(onRequest: (Int) -> Unit) {
    var typed by rememberSaveable { mutableStateOf(PayloadLimits.MAX_MTU.toString()) }
    Text(
        "Request MTU (${PayloadLimits.DEFAULT_MTU}–${PayloadLimits.MAX_MTU})",
        style = MaterialTheme.typography.labelLarge,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it.filter(Char::isDigit).take(MTU_DIGITS) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "MTU" },
        )
        FilledTonalButton(onClick = { typed.toIntOrNull()?.let(onRequest) }) { Text("Request") }
    }
}
