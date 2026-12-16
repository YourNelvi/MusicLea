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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.musiclea.app.domain.model.Video
import com.musiclea.app.platform.MediaPermissions
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.GlassContainer
import com.musiclea.app.ui.components.GlassMainShape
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
    val audioPermission = remember { MediaPermissions.audioReadPermission(Build.VERSION.SDK_INT) }
    val videoPermission = remember { MediaPermissions.videoReadPermission(Build.VERSION.SDK_INT) }
    var hasRequested by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onPermissionsChanged(
            audioGranted = context.hasPermission(audioPermission),
            videoGranted = context.hasPermission(videoPermission),
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, audioPermission, videoPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionsChanged(
                    audioGranted = context.hasPermission(audioPermission),
                    videoGranted = context.hasPermission(videoPermission),
                )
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
            // Both collections are offered at once; the platform ignores the ones the user
            // refuses and each section then says what it needs.
            launcher.launch(listOf(audioPermission, videoPermission).distinct().toTypedArray())
        }
    }

    LibraryScreen(
        state = state,
        onRequestPermission = onRequestPermission,
        onRefresh = viewModel::refresh,
        onMediumChange = viewModel::onMediumChange,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onMediumChange: (LibraryMedium) -> Unit,
    onQueryChange: (String) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canRescan = when (state.medium) {
        LibraryMedium.AUDIO -> state.permission == LibraryPermissionState.Granted
        LibraryMedium.VIDEO -> state.videoPermission == LibraryPermissionState.Granted
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Library",
            subtitle = state.summary(),
            trailing = if (canRescan) {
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

        LibraryMediumRow(
            medium = state.medium,
            onSelect = onMediumChange,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        // Finding and ordering a row only makes sense once there is something to look at, so the
        // controls appear with the first row and leave with the last.
        if (state.hasVisibleControls) {
            SearchConsole(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp),
            )
            SortRow(
                sort = state.sort,
                onSelect = onSortChange,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        when (state.medium) {
            LibraryMedium.AUDIO -> AudioSection(state, onRequestPermission, onRefresh, onQueryChange)
            LibraryMedium.VIDEO -> VideoSection(state, onRequestPermission, onRefresh, onQueryChange)
        }
    }
}

/** Whether the section on screen has rows the user can search and order. */
private val LibraryUiState.hasVisibleControls: Boolean
    get() = when (medium) {
        LibraryMedium.AUDIO -> permission != LibraryPermissionState.Denied && tracks.isNotEmpty()
        LibraryMedium.VIDEO -> videoPermission != LibraryPermissionState.Denied && videos.isNotEmpty()
    }

/**
 * The search console: the same glass field as the home link console, so typing into the app looks
 * the same wherever it happens.
 */
@Composable
private fun SearchConsole(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    GlassContainer(
        modifier = modifier.fillMaxWidth(),
        shape = GlassMainShape,
        selected = focused,
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { field ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = "Search the library",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        field()
                    }
                },
            )
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The order chips, the same chips the home and queue screens use for their choices. */
@Composable
private fun SortRow(
    sort: LibrarySort,
    onSelect: (LibrarySort) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "SORT",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LibrarySort.entries.forEach { option ->
            GlassChoice(
                label = option.label,
                selected = option == sort,
                onClick = { onSelect(option) },
            )
        }
    }
}

/** The two sections of the library, as the home screen offers its two kinds of download. */
@Composable
private fun LibraryMediumRow(
    medium: LibraryMedium,
    onSelect: (LibraryMedium) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibraryMedium.entries.forEach { option ->
            GlassChoice(
                label = option.label,
                selected = option == medium,
                onClick = { onSelect(option) },
            )
        }
    }
}

@Composable
private fun ColumnScope.AudioSection(
    state: LibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    when {
        state.permission == LibraryPermissionState.Denied -> MessagePane(
            icon = Icons.Filled.Lock,
            title = "Music access needed",
            body = "MusicLea reads the audio already on this device. Without this permission the library stays empty.",
            actionLabel = "Allow access",
            onAction = onRequestPermission,
        )

        // A failed refresh must not hide a library that is still stored on disk.
        state.visibleTracks.isNotEmpty() -> TrackList(
            tracks = state.visibleTracks,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        )

        state.audioNoMatches -> MessagePane(
            title = "No matches",
            body = "No song or artist mentions that text.",
            actionLabel = "Clear search",
            onAction = { onQueryChange("") },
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

        state.audioEmpty -> MessagePane(
            title = "No music found",
            body = "This device reports no music tracks. Add audio files and rescan.",
            actionLabel = "Rescan",
            onAction = onRefresh,
        )

        else -> Box(modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ColumnScope.VideoSection(
    state: LibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    when {
        state.videoPermission == LibraryPermissionState.Denied -> MessagePane(
            icon = Icons.Filled.Lock,
            title = "Video access needed",
            body = "MusicLea reads the videos already on this device. Without this permission the video library stays empty.",
            actionLabel = "Allow access",
            onAction = onRequestPermission,
        )

        // A failed refresh must not hide a library that is still stored on disk.
        state.visibleVideos.isNotEmpty() -> VideoList(
            videos = state.visibleVideos,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        )

        state.videoNoMatches -> MessagePane(
            title = "No matches",
            body = "No video or channel mentions that text.",
            actionLabel = "Clear search",
            onAction = { onQueryChange("") },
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
            body = "Reading the video library. This only takes a moment.",
        )

        state.videoEmpty -> MessagePane(
            title = "No videos found",
            body = "This device reports no videos. Add video files and rescan.",
            actionLabel = "Rescan",
            onAction = onRefresh,
        )

        else -> Box(modifier = Modifier.fillMaxSize())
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

/**
 * The whole video library on one tonal sheet, the same shape the audio list has: the two
 * sections are read the same way because they are two halves of the same screen.
 */
@Composable
internal fun VideoList(
    videos: List<Video>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
            items(items = videos, key = { video -> video.id }) { video ->
                VideoRow(video)
            }
        }
    }
}

@Composable
private fun VideoRow(video: Video) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(url = null, size = 48.dp, corner = 10.dp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(video.artist, video.height?.let { "${it}p" })
                    .joinToString(separator = " · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = video.durationMs.asDuration(),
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

/** The count under the title, in the words that fit the section on screen. */
private fun LibraryUiState.summary(): String = when (medium) {
    LibraryMedium.AUDIO -> when {
        isScanning -> "Scanning"
        scanFailed && tracks.isNotEmpty() -> "Scan failed · ${tracks.size} tracks"
        query.isNotBlank() && tracks.isNotEmpty() -> "${visibleTracks.size} of ${tracks.size} tracks"
        tracks.size == 1 -> "1 track"
        else -> "${tracks.size} tracks"
    }
    LibraryMedium.VIDEO -> when {
        videoPermission == LibraryPermissionState.Denied -> "Video access needed"
        isScanning -> "Scanning"
        scanFailed && videos.isNotEmpty() -> "Scan failed · ${videos.size} videos"
        query.isNotBlank() && videos.isNotEmpty() -> "${visibleVideos.size} of ${videos.size} videos"
        videos.size == 1 -> "1 video"
        else -> "${videos.size} videos"
    }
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
            onMediumChange = {},
            onQueryChange = {},
            onSortChange = {},
        )
    }
}
