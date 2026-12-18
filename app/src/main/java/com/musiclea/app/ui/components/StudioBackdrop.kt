package com.musiclea.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The room the app sits in: an obsidian base with two soft lights behind it.
 *
 * A flat near-black would read as an empty screen; the lights give the glass something to refract
 * and tell the top of the app from the bottom. Both come from the theme accents, so a palette
 * change moves the room with it instead of leaving two stray colours behind.
 */
@Composable
fun StudioBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(scheme.tertiary.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.02f),
                        radius = size.maxDimension * 0.65f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(scheme.primary.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(size.width * 0.02f, size.height * 0.78f),
                        radius = size.maxDimension * 0.55f,
                    ),
                )
            },
        content = content,
    )
}
