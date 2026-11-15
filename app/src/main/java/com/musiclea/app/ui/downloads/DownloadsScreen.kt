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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items = state.downloads, key = { download -> download.id }) { download ->
                    ListItem(
                        headlineContent = { Text(download.title) },
                        supportingContent = {
                            Text(download.supportingText())
                        },
                        trailingContent = {
                            Text(
                                text = download.trailingText(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.clickableWhenReady(download, onOpen),
                    )
                }
            }
        }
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

private fun Download.supportingText(): String = when (state) {
    DownloadState.QUEUED -> "Waiting to start"
    DownloadState.RUNNING -> "Downloading"
    DownloadState.COMPLETED -> listOfNotNull(artist, "In your music collection").joinToString(" · ")
    DownloadState.FAILED -> errorMessage ?: "The download failed"
}

private fun Download.trailingText(): String = when (state) {
    DownloadState.COMPLETED -> durationMs?.let { "${it / 1000}s" } ?: ""
    DownloadState.FAILED -> ""
    else -> ""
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
