package com.musiclea.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.DownloadStateMark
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
        modifier = modifier,
    )
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    handoffError: String? = null,
    onOpen: (Download) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = when (state.downloads.size) {
                    0 -> "Nothing yet"
                    1 -> "1 file"
                    else -> "${state.downloads.size} files"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()

        handoffError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (state.downloads.isEmpty()) {
            EmptyDownloads(modifier = Modifier.fillMaxSize())
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items = state.downloads, key = { download -> download.id }) { download ->
                    DownloadListItem(
                        download = download,
                        progress = state.progress[download.id],
                        onOpen = onOpen,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadListItem(
    download: Download,
    progress: Float?,
    onOpen: (Download) -> Unit,
) {
    val row = downloadRow(download, progress)

    ListItem(
        leadingContent = {
            Artwork(url = row.thumbnailUrl, size = 56.dp)
        },
        headlineContent = {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = row.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (row.state) {
                        DownloadState.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                row.progress?.let { fraction ->
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        trailingContent = {
            DownloadStateMark(
                state = row.state,
                label = row.label,
                progress = row.progress,
            )
        },
        modifier = Modifier.clickableWhenReady(download, onOpen),
    )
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

/**
 * A finished download opens the player's own app. The others have nothing to open yet.
 */
private fun Modifier.clickableWhenReady(
    download: Download,
    onOpen: (Download) -> Unit,
): Modifier = if (download.state == DownloadState.COMPLETED && download.destinationUri != null) {
    clickable { onOpen(download) }
} else {
    this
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
        setDataAndType(Uri.parse(uriText), "audio/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
