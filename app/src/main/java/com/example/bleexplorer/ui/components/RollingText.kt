package com.example.bleexplorer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/**
 * Text that rolls upwards when it changes.
 *
 * @param text current text.
 * @param style text style.
 * @param modifier layout modifier.
 * @param color text colour.
 */
@Composable
fun RollingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } +
                    fadeIn(motion.defaultEffectsSpec())) togetherWith
                    (slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } +
                            fadeOut(motion.fastEffectsSpec())) using
                    SizeTransform { _, _ -> motion.defaultSpatialSpec() }
        },
        label = "rollingText",
    ) { Text(it, style = style, color = color) }
}
