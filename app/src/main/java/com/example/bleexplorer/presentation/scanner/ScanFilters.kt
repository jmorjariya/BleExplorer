package com.example.bleexplorer.presentation.scanner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.components.SectionCard
import com.example.bleexplorer.ui.theme.tabularNumbers

/**
 * The most used filters as one-tap chips, plus a reset that appears while any filter is active.
 *
 * @param filter current filters.
 * @param onChange applies a filter transformation.
 * @param onReset resets all filters.
 * @param modifier layout modifier.
 */
@Composable
fun QuickFilters(
    filter: ScanFilterState,
    onChange: ((ScanFilterState) -> ScanFilterState) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleChip("Hide unnamed", filter.hideUnnamed) {
            onChange { it.copy(hideUnnamed = !it.hideUnnamed) }
        }
        ToggleChip("Nordic only", filter.nordicOnly) {
            onChange { it.copy(nordicOnly = !it.nordicOnly) }
        }
        val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedVisibility(filter.isActive, enter = fadeIn(effects), exit = fadeOut(effects)) {
            TextButton(onClick = onReset) { Text("Reset") }
        }
    }
}

/**
 * Filter chip with a check mark while it is on.
 *
 * @param label chip text.
 * @param selected whether the filter is on.
 * @param onClick toggles the filter.
 */
@Composable
private fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

/**
 * Detailed filters: name, address, service UUID and RSSI range.
 *
 * @param filter current filters.
 * @param onChange applies a filter transformation.
 * @param modifier layout modifier.
 */
@Composable
fun FilterPanel(
    filter: ScanFilterState,
    onChange: ((ScanFilterState) -> ScanFilterState) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard("Filters", Icons.Filled.Tune, modifier) {
        FilterField("Device name", filter.name) { v -> onChange { it.copy(name = v) } }
        FilterField("MAC address", filter.address) { v -> onChange { it.copy(address = v) } }
        FilterField("Service UUID (e.g. 180D)", filter.serviceUuid, ImeAction.Done) { v ->
            onChange { it.copy(serviceUuid = v) }
        }
        RssiRangeSlider(filter.minRssi, filter.maxRssi) { min, max ->
            onChange { it.copy(minRssi = min, maxRssi = max) }
        }
    }
}

/**
 * Single-line filter text with a clear button.
 *
 * @param label field label.
 * @param value current text.
 * @param imeAction keyboard action.
 * @param onChange called with the new text.
 */
@Composable
private fun FilterField(
    label: String,
    value: String,
    imeAction: ImeAction = ImeAction.Next,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        trailingIcon = if (value.isEmpty()) {
            null
        } else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, "Clear $label") } }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * RSSI range selector. The slider keeps its own state while dragging (so the label updates
 * live) and commits the range to the filter when the drag ends, avoiding a refilter of the
 * device list on every pixel of movement.
 *
 * @param min current lower bound in dBm.
 * @param max current upper bound in dBm.
 * @param onCommit called with the new bounds when the user lets go.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RssiRangeSlider(min: Int, max: Int, onCommit: (Int, Int) -> Unit) {
    val scale = WEAKEST_RSSI.toFloat()..STRONGEST_RSSI.toFloat()
    val state = remember(min, max) { RangeSliderState(min.toFloat(), max.toFloat(), 0, scale) }
    Column {
        Text(
            "RSSI ${state.startValue.toInt()} to ${state.endValue.toInt()} dBm",
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
        )
        RangeSlider(
            state = state,
            onValueChange = { range ->
                state.startValue = range.start
                state.endValue = range.endInclusive
            },
            onValueChangeFinished = { onCommit(state.startValue.toInt(), state.endValue.toInt()) },
        )
    }
}
