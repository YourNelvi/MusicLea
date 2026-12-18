package com.musiclea.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp

/**
 * The one glass surface of the Dark Studio Glass system.
 *
 * A translucent fill under a one-pixel bevel is what separates this identity from a flat Material
 * card, so every panel, dock and sheet is built from this composable instead of re-declaring the
 * same brush. The fill and the bevel are fixed by the design system on purpose: changing them in
 * one screen would make the rest look inconsistent.
 *
 * @param shape the container radius; the default is the main-container radius of the system.
 * @param contentPadding inner breathing room, applied after the border so content never touches it.
 */
@Composable
fun GlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = GlassMainShape,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    selected: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) primary.copy(alpha = 0.12f) else GlassFill)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                brush = if (selected) SolidColor(primary) else GlassBorderBrush,
                shape = shape,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Main containers: panels and sheets. */
internal val GlassMainShape = RoundedCornerShape(18.dp)

/** Queue rows and list items nested inside a main container. */
internal val GlassItemShape = RoundedCornerShape(12.dp)

/** Technical labels and badges. */
internal val GlassLabelShape = RoundedCornerShape(8.dp)

private val GlassFill = Color(0xFF141821).copy(alpha = 0.72f)

private val GlassBorderBrush = Brush.verticalGradient(
    listOf(
        Color.White.copy(alpha = 0.18f),
        Color.White.copy(alpha = 0.04f),
    ),
)
