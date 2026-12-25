package com.example.bleexplorer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Colour family of a [Tag]. */
enum class TagTone { NEUTRAL, PRIMARY, SECONDARY, TERTIARY }

/**
 * Small label that only informs. Unlike a Material chip it is not a button, so taps reach the
 * card behind it and screen readers do not announce an action.
 *
 * @param label text.
 * @param modifier layout modifier.
 * @param icon optional leading icon.
 * @param tone colour family.
 */
@Composable
fun Tag(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: TagTone = TagTone.SECONDARY,
) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        TagTone.NEUTRAL -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        TagTone.PRIMARY -> scheme.primaryContainer to scheme.onPrimaryContainer
        TagTone.SECONDARY -> scheme.secondaryContainer to scheme.onSecondaryContainer
        TagTone.TERTIARY -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = container,
        contentColor = content,
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(14.dp)) }
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
