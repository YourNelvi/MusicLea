package com.musiclea.app.ui.library

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.model.Track
import com.musiclea.app.platform.MediaPermissions
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.ScreenHeader
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun LibraryRoute(
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = remember { MediaPermissions.audioReadPermission(Build.VERSION.SDK_INT) }
    var hasRequested by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onPermissionChanged(granted) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionChanged(context.hasPermission(permission))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val onRequestPermission: () -> Unit = {
        if (hasRequested) {
            context.openAppSettings()
        } else {
            hasRequested = true
            launcher.launch(permission)
        }
    }

    LibraryScreen(
        state = state,
        onRequestPermission = onRequestPermission,
        onRefresh = viewModel::refresh,
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Library",
            subtitle = state.summary(),
            trailing = if (state.permission == LibraryPermissionState.Granted) {
                {
                    IconButton(onClick = onRefresh, enabled = !state.isScanning) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Rescan",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                null
            },
        )

        when {
            state.permission == LibraryPermissionState.Denied -> MessagePane(
                icon = Icons.Filled.Lock,
                title = "Music access needed",
                body = "MusicLea reads the audio already on this device. Without this permission the library stays empty.",
                actionLabel = "Allow access",
                onAction = onRequestPermission,
            )

            // A failed refresh must not hide a library that is still stored on disk.
            state.tracks.isNotEmpty() -> TrackList(
                tracks = state.tracks,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            )

            state.scanFailed -> MessagePane(
                icon = Icons.Filled.Warning,
                title = "Scan failed",
                body = "The device library could not be read.",
                actionLabel = "Try again",
                onAction = onRefresh,
            )

            state.isScanning -> MessagePane(
                title = "Scanning your device",
                body = "Reading the audio library. This only takes a moment.",
            )

            state.isEmpty -> MessagePane(
                title = "No music found",
                body = "This device reports no music tracks. Add audio files and rescan.",
                actionLabel = "Rescan",
                onAction = onRefresh,
            )

            else -> Box(modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * The whole library on one tonal sheet.
 *
 * A list of a few hundred rows is read as one block, not as a few hundred cards: the tone belongs
 * to the sheet, so the rows stay quiet and no line has to separate them.
 */
@Composable
internal fun TrackList(
    tracks: List<Track>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
            items(items = tracks, key = { track -> track.id }) { track ->
                TrackRow(track)
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(url = albumArtUrl(track.albumId), size = 48.dp, corner = 10.dp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(track.artist, track.album).joinToString(separator = " · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = track.durationMs.asDuration(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessagePane(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

/** The count under the title, in the words that fit it. */
private fun LibraryUiState.summary(): String = when {
    isScanning -> "Scanning"
    scanFailed && tracks.isNotEmpty() -> "Scan failed · ${tracks.size} tracks"
    tracks.size == 1 -> "1 track"
    else -> "${tracks.size} tracks"
}

private fun Long.asDuration(): String {
    val totalSeconds = this / 1_000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LibraryScreenPreview() {
    MusicLeaTheme {
        LibraryScreen(
            state = LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(
                    Track(
                        id = 1L,
                        title = "Midnight City",
                        artist = "M83",
                        album = "Hurry Up, We're Dreaming",
                        durationMs = 243_000,
                        uri = "content://media/external/audio/media/1",
                    ),
                    Track(
                        id = 2L,
                        title = "Teardrop",
                        artist = "Massive Attack",
                        album = "Mezzanine",
                        durationMs = 330_000,
                        uri = "content://media/external/audio/media/2",
                    ),
                ),
            ),
            onRequestPermission = {},
            onRefresh = {},
        )
    }
}
