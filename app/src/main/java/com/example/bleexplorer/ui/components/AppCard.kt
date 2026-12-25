package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.LocalIsDarkTheme
import com.example.bleexplorer.ui.theme.MonoTextStyle
import com.example.bleexplorer.ui.theme.card
import com.example.bleexplorer.ui.theme.pressScale
import com.example.bleexplorer.ui.theme.selectedCard

/** Opacity of the hairline around cards that are not selected. */
private const val OUTLINE_ALPHA = 0.5f

/** Share of a [FactRow]'s width given to its label. */
private const val FACT_LABEL_WEIGHT = 0.4f

/** Above this font scale a [FactRow] puts its label above the value. */
private const val STACKED_FONT_SCALE = 1.3f

/**
 * Card used for every list item and section, so all screens share one look.
 *
 * Clickable cards shrink slightly while pressed, and selection changes fade.
 *
 * @param modifier layout modifier.
 * @param onClick makes the whole card a button when set.
 * @param selected highlights the card and tells screen readers that it is selected.
 * @param content card body.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val container by animateColorAsState(
        if (selected) scheme.selectedCard(dark) else scheme.card(dark),
        colorSpec,
        label = "cardContainer",
    )
    val outline by animateColorAsState(
        if (selected) scheme.secondary else scheme.outlineVariant.copy(alpha = OUTLINE_ALPHA),
        colorSpec,
        label = "cardOutline",
    )
    val colors =
        CardDefaults.cardColors(containerColor = container, contentColor = scheme.onSurface)
    val border = BorderStroke(if (selected) 2.dp else 1.dp, outline)
    val shape = MaterialTheme.shapes.large
    if (onClick == null) {
        Card(modifier.fillMaxWidth(), shape, colors, border = border, content = content)
        return
    }
    val interactions = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        modifier = modifier
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .pressScale(interactions)
            .fillMaxWidth(),
        shape = shape,
        colors = colors,
        border = border,
        interactionSource = interactions,
        content = content,
    )
}

/**
 * Titled card, the building block of the details and settings screens.
 *
 * @param title section heading.
 * @param icon illustrates the section.
 * @param modifier layout modifier.
 * @param content section rows.
 */
@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconBadge(icon)
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
            content()
        }
    }
}

/**
 * Icon on a tinted rounded square.
 *
 * @param icon the icon.
 * @param modifier layout modifier.
 */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(36.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * One labelled value, read out as a single item by screen readers.
 *
 * @param label what the value is.
 * @param value the value.
 * @param modifier layout modifier.
 * @param mono use the monospaced style, for UUIDs and hex.
 */
@Composable
fun FactRow(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false) {
    val body = MaterialTheme.typography.bodyMedium
    val valueStyle = if (mono) MonoTextStyle else body
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val row = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
    if (LocalDensity.current.fontScale > STACKED_FONT_SCALE) {
        Column(row) {
            Text(label, style = body, color = labelColor)
            Text(value, style = valueStyle)
        }
        return
    }
    Row(row, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            Modifier
                .weight(FACT_LABEL_WEIGHT)
                .alignByBaseline(),
            style = body,
            color = labelColor,
        )
        Text(
            value,
            Modifier
                .weight(1f - FACT_LABEL_WEIGHT)
                .alignByBaseline(),
            style = valueStyle,
        )
    }
}
