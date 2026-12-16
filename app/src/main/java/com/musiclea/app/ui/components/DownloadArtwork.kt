package com.musiclea.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.model.DownloadState

/**
 * The cover art of a download, with the state of that download drawn on top of it.
 *
 * The state belongs to the picture instead of a trailing column: while the file is coming down a
 * thin ring fills over a tonal disc, and when it lands the ring gives way to a badge in the
 * corner. Nothing here turns into a full-width bar, so the row keeps one place for the art and
 * the eye finds the progress without scanning across the screen.
 *
 * @param label what a reader that cannot see the mark hears instead of it.
 * @param progress how much of the file is done, between 0 and 1, only while it runs.
 */
@Composable
fun DownloadArtwork(
    url: String?,
    state: DownloadState,
    label: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    size: Dp = 56.dp,
    corner: Dp = 12.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = label },
    ) {
        Artwork(url = url, size = size, corner = corner)

        AnimatedContent(
            targetState = state,
            transitionSpec = {
                fadeIn(tween(durationMillis = 180)) togetherWith fadeOut(tween(durationMillis = 120))
            },
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
            label = "download-state",
        ) { current ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (current) {
                    DownloadState.DOWNLOADING -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(corner))
                            .background(Color.Black.copy(alpha = SCRIM_ALPHA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            progress = { progress ?: 0f },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(RING_INSET),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            trackColor = Color.White.copy(alpha = TRACK_ALPHA),
                        )
                    }

                    // The file is coming down but the percentage is not known yet: the ring turns
                    // without a fraction instead of pretending to be stuck at zero.
                    DownloadState.INSPECTING,
                    DownloadState.POST_PROCESSING,
                    -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(corner))
                            .background(Color.Black.copy(alpha = SCRIM_ALPHA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(RING_INSET),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                        )
                    }

                    DownloadState.COMPLETED -> StateBadge(
                        icon = Icons.Filled.Check,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        container = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = BADGE_OVERHANG, y = BADGE_OVERHANG),
                    )

                    DownloadState.FAILED -> StateBadge(
                        icon = Icons.Filled.Warning,
                        tint = MaterialTheme.colorScheme.onError,
                        container = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = BADGE_OVERHANG, y = BADGE_OVERHANG),
                    )

                    // The user stopped it, so the mark says so instead of blaming the source.
                    DownloadState.CANCELED -> StateBadge(
                        icon = Icons.Filled.Close,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        container = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = BADGE_OVERHANG, y = BADGE_OVERHANG),
                    )

                    // A queued download has not started, so it has nothing to report over the art.
                    DownloadState.QUEUED -> Unit
                }
            }
        }
    }
}

@Composable
private fun StateBadge(
    icon: ImageVector,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            // The parent box already speaks for the whole mark.
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * How much the picture is dimmed while the file comes down.
 *
 * The ring has to stay legible over any cover, and a cover can be almost white: dimming the
 * picture is what buys the contrast, in both themes, without painting a surface of the app's own
 * over art that belongs to the track.
 */
private const val SCRIM_ALPHA = 0.40f

/** The ring's track, faint enough to read as the part still to come. */
private const val TRACK_ALPHA = 0.30f

/** The air between the ring and the edge of the picture. */
private val RING_INSET = 9.dp

/** How far a corner badge pokes past the artwork, so it reads as a badge and not a crop. */
private val BADGE_OVERHANG = 3.dp
