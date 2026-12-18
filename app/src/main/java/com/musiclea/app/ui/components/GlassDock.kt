package com.musiclea.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musiclea.app.ui.navigation.MusicLeaDestination

private val DockHeight = 62.dp
private val DockPadding = 6.dp
private val IndicatorSize = 44.dp

/**
 * The floating dock: three places, one glass pill, no labels.
 *
 * The selected place is a filled lime circle, the only thing on the screen carrying the accent at
 * rest, so the eye reads where it is before it reads anything else. The badge on Downloads uses the
 * secondary accent instead of the primary: a lime badge over the lime selected circle would
 * disappear exactly when a download is running and that place is open.
 *
 * The pill is the whole bar rather than a row inside one: Material's navigation bar is
 * deliberately not used, and the height is the design system's 62 dp so the dock reads as one
 * object instead of a strip with icons on it.
 */
@Composable
fun GlassDock(
    selectedRoute: String,
    activeDownloads: Int,
    onSelect: (MusicLeaDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassContainer(
        modifier = modifier
            .fillMaxWidth()
            .height(DockHeight),
        shape = CircleShape,
        contentPadding = PaddingValues(DockPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DockPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MusicLeaDestination.entries.forEach { destination ->
                val selected = destination.route == selectedRoute
                val running = destination == MusicLeaDestination.Downloads && activeDownloads > 0
                val indicator by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "dockIndicator",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(IndicatorSize)
                        .clickable { onSelect(destination) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(IndicatorSize)
                            .clip(CircleShape)
                            .background(indicator),
                        contentAlignment = Alignment.Center,
                    ) {
                        BadgedBox(
                            badge = {
                                if (running) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                    ) {
                                        Text(
                                            text = activeDownloads.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
