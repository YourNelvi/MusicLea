package com.musiclea.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.DownloadArtwork
import com.musiclea.app.ui.components.ScreenHeader
import com.musiclea.app.ui.components.TonalRow
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun DownloadsRoute(
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var handoffError by remember { mutableStateOf<String?>(null) }

    DownloadsScreen(
        state = state,
        handoffError = handoffError,
        onOpen = { download ->
            val opened = context.openInPlayer(download.destinationUri)
            handoffError = if (opened) null else "No app on this device can open that file"
        },
        onCancel = { download -> viewModel.cancel(download.id) },
        modifier = modifier,
    )
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onOpen: (Download) -> Unit,
    onCancel: (Download) -> Unit,
    modifier: Modifier = Modifier,
    handoffError: String? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Downloads",
            subtitle = state.summary(),
        )

        handoffError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        if (state.downloads.isEmpty()) {
            EmptyDownloads(modifier = Modifier.fillMaxSize())
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = state.downloads, key = { download -> download.id }) { download ->
                    DownloadRowCard(
                        download = download,
                        progress = state.progress[download.id],
                        onOpen = onOpen,
                        onCancel = { onCancel(download) },
                    )
                }
            }
        }
    }
}

/**
 * One attempt, as a card.
 *
 * While the file is coming down its surface is raised a tone, because it is the row that is doing
 * something; a finished or failed one sits back down. The state itself lives on the artwork, so the
 * text column is left for the name and the facts.
 */
@Composable
private fun DownloadRowCard(
    download: Download,
    progress: Float?,
    onOpen: (Download) -> Unit,
    onCancel: () -> Unit,
) {
    val row = downloadRow(download, progress)
    val failed = row.state == DownloadState.FAILED
    val active = row.state == DownloadState.RUNNING
    val cancellable = row.state == DownloadState.QUEUED || row.state == DownloadState.RUNNING

    val open: (() -> Unit)? =
        if (download.state == DownloadState.COMPLETED && download.destinationUri != null) {
            { onOpen(download) }
        } else {
            null
        }

    TonalRow(
        modifier = Modifier.fillMaxWidth(),
        onClick = open,
        containerColor = if (active) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        DownloadArtwork(
            url = row.thumbnailUrl,
            state = row.state,
            label = row.label,
            progress = row.progress,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.detail,
                style = MaterialTheme.typography.labelMedium,
                color = if (failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (cancellable) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel download",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloads(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(url = null, size = 96.dp, corner = 28.dp)
        Text(
            text = "Nothing downloaded yet",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Tracks you download will appear here, ready to hand off to your player.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The count under the title, in the words that fit it. */
private fun DownloadsUiState.summary(): String = when (downloads.size) {
    0 -> "Nothing yet"
    1 -> "1 file"
    else -> "${downloads.size} files"
}

/**
 * Hands the file to whichever app the user wants to listen with.
 *
 * MusicLea never plays audio itself: the file already lives in the shared music collection, and
 * this only points the user's own player at it.
 */
private fun Context.openInPlayer(uriText: String?): Boolean {
    if (uriText == null) return false
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uriText.toUri(), "audio/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DownloadsScreenPreview() {
    MusicLeaTheme {
        DownloadsScreen(
            state = DownloadsUiState(
                downloads = listOf(
                    Download(
                        id = "a",
                        sourceUrl = "https://www.youtube.com/watch?v=a",
                        sourceId = "a",
                        title = "Sunset Lover",
                        artist = "Petit Biscuit",
                        durationMs = 238_000,
                        thumbnailUrl = null,
                        state = DownloadState.RUNNING,
                        bytesWritten = 1_400_000,
                        destinationUri = null,
                        errorMessage = null,
                        createdAt = 0L,
                    ),
                    Download(
                        id = "b",
                        sourceUrl = "https://www.youtube.com/watch?v=b",
                        sourceId = "b",
                        title = "Intro",
                        artist = "The xx",
                        durationMs = 128_000,
                        thumbnailUrl = null,
                        state = DownloadState.COMPLETED,
                        bytesWritten = 4_100_000,
                        destinationUri = "content://media/external/audio/media/9",
                        errorMessage = null,
                        createdAt = 0L,
                    ),
                ),
                progress = mapOf("a" to 0.62f),
            ),
            onOpen = {},
            onCancel = {},
        )
    }
}
