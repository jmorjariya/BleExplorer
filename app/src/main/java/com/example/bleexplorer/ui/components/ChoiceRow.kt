package com.example.bleexplorer.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Narrow enough for labels like "Low latency" to fit three abreast on a small phone. */
private val LabelPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)

/** Outline of the whole group, whether its buttons are side by side or stacked. */
private val GroupShape = RoundedCornerShape(24.dp)

/**
 * Connected buttons to choose one of a few options. The chosen one fills with the primary
 * colour and rounds off. Long labels wrap, and the buttons move below each other where a single
 * word would not fit, for example with very large text.
 *
 * @param options all options, in display order.
 * @param selected current option.
 * @param label names an option.
 * @param modifier layout modifier.
 * @param onSelect called with the new option.
 */
@Composable
fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    EqualButtons(modifier.clip(GroupShape).selectableGroup()) {
        options.forEach { option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = {
                    if (option != selected) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    onSelect(option)
                },
                modifier = Modifier.semantics { role = Role.RadioButton },
                shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                contentPadding = LabelPadding,
            ) { Text(label(option), textAlign = TextAlign.Center) }
        }
    }
}

/** Gives all buttons the same size, side by side if every word fits and stacked otherwise. */
@Composable
private fun EqualButtons(modifier: Modifier, buttons: @Composable () -> Unit) {
    Layout(buttons, modifier) { measurables, constraints ->
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx()
        val last = measurables.lastIndex
        val share = (constraints.maxWidth - gap * last) / measurables.size
        val stacked = measurables.any { it.minIntrinsicWidth(Constraints.Infinity) > share }
        val width = if (stacked) constraints.maxWidth else share
        val height = measurables.maxOf { it.minIntrinsicHeight(width) }
        val stepX = if (stacked) 0 else width + gap
        val stepY = if (stacked) height + gap else 0
        val placeables = measurables.map { it.measure(Constraints.fixed(width, height)) }
        layout(stepX * last + width, stepY * last + height) {
            placeables.forEachIndexed { index, button ->
                button.placeRelative(stepX * index, stepY * index)
            }
        }
    }
}
