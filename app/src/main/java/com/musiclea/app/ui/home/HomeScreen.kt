package com.musiclea.app.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.ui.components.DownloadArtwork
import com.musiclea.app.ui.components.DownloadSetupSheet
import com.musiclea.app.ui.components.TonalRow
import com.musiclea.app.ui.components.label
import com.musiclea.app.ui.downloads.downloadRow
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun HomeRoute(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onUrlChange = viewModel::onUrlChange,
        onDownload = viewModel::onDownload,
        onCancel = viewModel::onCancel,
        onFormatChange = viewModel::onFormatChange,
        onQualityChange = viewModel::onQualityChange,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

/**
 * The screen that starts everything: one link, one action, and the current setup on one line.
 *
 * The format and the quality are the only technical choices the app has, so they stay behind a
 * sheet and the screen shows just what they are right now. Nothing else competes with the button.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onUrlChange: (String) -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSetup by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "MusicLea",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "Paste a link and the audio lands in your music collection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        OutlinedTextField(
            value = state.url,
            onValueChange = onUrlChange,
            label = { Text("Link") },
            placeholder = { Text("https://") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onDownload() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = onDownload,
            enabled = state.url.isNotBlank(),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Download")
        }

        state.rejection?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        TonalRow(
            modifier = Modifier.fillMaxWidth(),
            onClick = { showSetup = true },
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Format & quality",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${state.options.format.label()} · ${state.options.quality.label()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.current?.let { download ->
            DownloadStatusCard(download = download, progress = state.progress, onCancel = onCancel)
        }
    }

    if (showSetup) {
        DownloadSetupSheet(
            options = state.options,
            onFormatChange = onFormatChange,
            onQualityChange = onQualityChange,
            onDismiss = { showSetup = false },
        )
    }
}

/**
 * The one download the screen follows.
 *
 * The card is raised to a higher tone than the setup row, because it is the thing that is
 * happening right now; a finished one stays on the same tone and only changes its mark.
 */
@Composable
private fun DownloadStatusCard(
    download: Download,
    progress: Float,
    onCancel: () -> Unit,
) {
    val row = downloadRow(download, progress)
    val failed = row.state == DownloadState.FAILED
    val cancellable = row.state == DownloadState.QUEUED || row.state == DownloadState.RUNNING

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DownloadArtwork(
                url = row.thumbnailUrl,
                state = row.state,
                label = row.label,
                progress = row.progress,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    row.percent?.let { percent ->
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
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
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeScreenPreview() {
    MusicLeaTheme {
        HomeScreen(
            state = HomeUiState(url = "https://www.youtube.com/watch?v=jNQXAC9IVRw"),
            onUrlChange = {},
            onDownload = {},
            onCancel = {},
            onFormatChange = {},
            onQualityChange = {},
            onOpenSettings = {},
        )
    }
}
