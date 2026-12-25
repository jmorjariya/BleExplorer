package com.example.bleexplorer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.ui.theme.HeroColors
import com.example.bleexplorer.ui.theme.heroColors

/**
 * Gradient card for the most important thing on a screen.
 *
 * @param modifier layout modifier.
 * @param content card body, given the colours that are readable on the gradient.
 */
@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable (HeroColors) -> Unit) {
    val hero = heroColors()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        contentColor = hero.content,
    ) {
        Box(
            Modifier
                .background(hero.brush)
                .padding(16.dp),
        ) { content(hero) }
    }
}
