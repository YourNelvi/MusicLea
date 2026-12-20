package com.musiclea.app.ui.lyrics

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.model.Track
import com.musiclea.app.platform.MediaPermissions
import com.musiclea.app.platform.PowerampLyricsRequest
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.GlassContainer
import com.musiclea.app.ui.components.GlassMainShape
import com.musiclea.app.ui.components.ScreenHeader
import com.musiclea.app.ui.components.TonalRow
import com.musiclea.app.ui.downloads.formatBytes
import com.musiclea.app.ui.downloads.formatDuration
import com.musiclea.app.ui.library.LibraryPermissionState
import com.musiclea.app.ui.library.albumArtUrl
import org.koin.androidx.compose.koinViewModel

@Composable
fun LyricsRoute(
    modifier: Modifier = Modifier,
    viewModel: LyricsViewModel = koinViewModel(),
    incomingPowerampTrack: PowerampLyricsRequest? = null,
    onPowerampTrackHandled: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(incomingPowerampTrack) {
        val track = incomingPowerampTrack ?: return@LaunchedEffect
        viewModel.onPowerampTrack(track)
        onPowerampTrackHandled()
    }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioPermission = remember { MediaPermissions.audioReadPermission(Build.VERSION.SDK_INT) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onPermissionChanged(granted)
    }

    val writeRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    DisposableEffect(lifecycleOwner, audioPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    audioPermission,
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.onPermissionChanged(granted)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.activeSheet?.needsWritePermissionUri) {
        val uriText = state.activeSheet?.needsWritePermissionUri ?: return@LaunchedEffect
        val uri = runCatching { Uri.parse(uriText) }.getOrNull()
        if (uri == null) {
            viewModel.onWritePermissionResult(false)
            return@LaunchedEffect
        }
        runCatching {
            val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
            writeRequestLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
        }.onFailure {
            viewModel.onWritePermissionResult(false)
        }
    }

    LyricsScreen(
        state = state,
        onGrantPermission = { permissionLauncher.launch(audioPermission) },
        onRescan = viewModel::onRescan,
        onFilterQueryChanged = viewModel::onFilterQueryChanged,
        onSortChange = viewModel::onSortChange,
        onShowFoldersChange = viewModel::onShowFoldersChange,
        onSelectFolder = viewModel::onSelectFolder,
        onManualTitleChanged = viewModel::onManualTitleChanged,
        onManualArtistChanged = viewModel::onManualArtistChanged,
        onSearchManual = viewModel::onSearchManual,
        onTrackSelected = viewModel::onTrackSelected,
        onSheetTitleChanged = viewModel::onSheetTitleChanged,
        onSheetArtistChanged = viewModel::onSheetArtistChanged,
        onRetrySheetSearch = viewModel::onRetrySheetSearch,
        onSelectCandidate = viewModel::onSelectCandidate,
        onSelectMode = viewModel::onSelectMode,
        onEmbedLyrics = viewModel::onEmbedLyrics,
        onSaveLrcFile = viewModel::onSaveLrcFile,
        onDismissSheet = viewModel::onDismissSheet,
        modifier = modifier,
    )
}

@Composable
fun LyricsScreen(
    state: LyricsUiState,
    onGrantPermission: () -> Unit,
    onRescan: () -> Unit,
    onFilterQueryChanged: (String) -> Unit,
    onSortChange: (LyricsSort) -> Unit,
    onShowFoldersChange: (Boolean) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onManualTitleChanged: (String) -> Unit,
    onManualArtistChanged: (String) -> Unit,
    onSearchManual: () -> Unit,
    onTrackSelected: (Track) -> Unit,
    onSheetTitleChanged: (String) -> Unit,
    onSheetArtistChanged: (String) -> Unit,
    onRetrySheetSearch: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onSelectMode: (LyricsMode) -> Unit,
    onEmbedLyrics: () -> Unit,
    onSaveLrcFile: () -> Unit = {},
    onDismissSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Letras",
            subtitle = when {
                state.permission != LibraryPermissionState.Granted -> "Buscador LRCLIB e incrustación"
                state.isScanning -> "Escaneando canciones…"
                state.tracks.isEmpty() -> "Sin canciones detectadas"
                state.filterQuery.isNotBlank() -> "${state.visibleTracks.size} de ${state.tracks.size} canciones"
                state.tracks.size == 1 -> "1 canción en tu dispositivo"
                else -> "${state.tracks.size} canciones en tu dispositivo"
            },
            trailing = if (state.permission == LibraryPermissionState.Granted) {
                {
                    IconButton(onClick = onRescan, enabled = !state.isScanning) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Reescanear canciones",
                        )
                    }
                }
            } else {
                null
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "manual-search") {
                ManualLyricsSearchCard(
                    title = state.manualTitle,
                    artist = state.manualArtist,
                    onTitleChanged = onManualTitleChanged,
                    onArtistChanged = onManualArtistChanged,
                    onSearch = onSearchManual,
                )
            }

            if (state.permission != LibraryPermissionState.Granted) {
                item(key = "permission-card") {
                    LyricsPermissionCard(onGrantPermission = onGrantPermission)
                }
            } else {
                item(key = "filter-bar") {
                    LyricsFilterField(
                        query = state.filterQuery,
                        onQueryChanged = onFilterQueryChanged,
                    )
                }

                item(key = "view-and-sort") {
                    LyricsControlsBar(
                        showFolders = state.showFolders,
                        selectedSort = state.sort,
                        onShowFoldersChange = onShowFoldersChange,
                        onSortChange = onSortChange,
                    )
                }

                if (state.selectedFolder != null) {
                    item(key = "folder-back") {
                        TonalRow(onClick = { onSelectFolder(null) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver a carpetas",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Carpetas / ${state.selectedFolder}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (state.isScanning && state.tracks.isEmpty()) {
                    item(key = "scanning") {
                        GlassContainer(
                            modifier = Modifier.fillMaxWidth(),
                            shape = GlassMainShape,
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Buscando canciones en el dispositivo…",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                } else if (state.scanFailed && state.tracks.isEmpty()) {
                    item(key = "scan-failed") {
                        LyricsEmptyCard(
                            title = "No se pudo leer la música",
                            body = "Intenta reescanear para cargar tu lista de canciones.",
                            actionLabel = "Reintentar",
                            onAction = onRescan,
                        )
                    }
                } else if (state.tracks.isEmpty()) {
                    item(key = "empty-tracks") {
                        LyricsEmptyCard(
                            title = "No se encontraron canciones",
                            body = "Agrega archivos de música al teléfono y toca Reescanear.",
                            actionLabel = "Reescanear",
                            onAction = onRescan,
                        )
                    }
                } else if (state.showFolders && state.selectedFolder == null && state.filterQuery.isBlank()) {
                    items(
                        items = state.folders,
                        key = { "folder:${it.path}" },
                    ) { folder ->
                        DeviceFolderRow(
                            folder = folder,
                            onClick = { onSelectFolder(folder.path) },
                        )
                    }
                } else if (state.visibleTracks.isEmpty()) {
                    item(key = "no-matches") {
                        LyricsEmptyCard(
                            title = "Sin coincidencias",
                            body = "Ninguna canción o artista coincide con esa búsqueda.",
                            actionLabel = "Limpiar filtro",
                            onAction = { onFilterQueryChanged("") },
                        )
                    }
                } else {
                    items(
                        items = state.visibleTracks,
                        key = { it.id },
                    ) { track ->
                        DeviceTrackRow(
                            track = track,
                            onClick = { onTrackSelected(track) },
                        )
                    }
                }
            }
        }
    }

    state.activeSheet?.let { sheet ->
        LyricsResultDialog(
            state = sheet,
            saveLrcEnabled = state.saveLrcEnabled,
            onTitleChanged = onSheetTitleChanged,
            onArtistChanged = onSheetArtistChanged,
            onRetrySearch = onRetrySheetSearch,
            onSelectCandidate = onSelectCandidate,
            onSelectMode = onSelectMode,
            onEmbed = onEmbedLyrics,
            onSaveLrc = onSaveLrcFile,
            onDismiss = onDismissSheet,
        )
    }
}

@Composable
private fun ManualLyricsSearchCard(
    title: String,
    artist: String,
    onTitleChanged: (String) -> Unit,
    onArtistChanged: (String) -> Unit,
    onSearch: () -> Unit,
) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Buscador manual (LRCLIB)",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Busca letras sincronizadas (.lrc) o en texto plano para cualquier canción, aunque no la hayas descargado aquí.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChanged,
                label = { Text("Título de la canción") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = artist,
                onValueChange = onArtistChanged,
                label = { Text("Artista (opcional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onSearch,
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text("Buscar letra")
            }
        }
    }
}

@Composable
private fun LyricsPermissionCard(onGrantPermission: () -> Unit) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Tu música del dispositivo",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Concede acceso al audio del teléfono para listar todas tus canciones (incluidas las que ya tenías) y buscar o incrustar sus letras.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onGrantPermission,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Permitir acceso a música")
            }
        }
    }
}

@Composable
private fun LyricsFilterField(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChanged,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Filtrar tu lista por canción o artista",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = "Limpiar filtro",
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsControlsBar(
    showFolders: Boolean,
    selectedSort: LyricsSort,
    onShowFoldersChange: (Boolean) -> Unit,
    onSortChange: (LyricsSort) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChoice(
                label = "Carpetas",
                selected = showFolders,
                onClick = { onShowFoldersChange(true) },
            )
            GlassChoice(
                label = "Todas",
                selected = !showFolders,
                onClick = { onShowFoldersChange(false) },
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LyricsSort.entries) { sort ->
                GlassChoice(
                    label = sort.label,
                    selected = selectedSort == sort,
                    onClick = { onSortChange(sort) },
                )
            }
        }
    }
}

@Composable
private fun DeviceFolderRow(
    folder: LyricsFolderGroup,
    onClick: () -> Unit,
) {
    TonalRow(onClick = onClick) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = folder.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val countText = if (folder.trackCount == 1) "1 canción" else "${folder.trackCount} canciones"
            val sizeText = folder.totalBytes.takeIf { it > 0L }?.let(::formatBytes)
            val subtitle = listOfNotNull(
                folder.path.takeIf { it != folder.displayName },
                countText,
                sizeText,
            ).joinToString(" · ")
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "Abrir",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun DeviceTrackRow(
    track: Track,
    onClick: () -> Unit,
) {
    TonalRow(onClick = onClick) {
        Artwork(
            url = albumArtUrl(track.albumId),
            size = 48.dp,
        )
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
                text = listOfNotNull(
                    track.artist.takeIf { it.isNotBlank() },
                    track.album?.takeIf { it.isNotBlank() },
                    track.sizeBytes.takeIf { it > 0L }?.let(::formatBytes),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "Letra",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun LyricsEmptyCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun LyricsResultDialog(
    state: LyricsSheetState,
    saveLrcEnabled: Boolean,
    onTitleChanged: (String) -> Unit,
    onArtistChanged: (String) -> Unit,
    onRetrySearch: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onSelectMode: (LyricsMode) -> Unit,
    onEmbed: () -> Unit,
    onSaveLrc: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var copiedNotice by remember(state.displayedLyrics) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = state.result?.trackName?.ifBlank { state.queryTitle } ?: state.queryTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val artistLabel = state.result?.artistName ?: state.queryArtist.takeIf { it.isNotBlank() }
                if (!artistLabel.isNullOrBlank()) {
                    Text(
                        text = artistLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.queryTitle,
                    onValueChange = onTitleChanged,
                    label = { Text("Título") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.queryArtist,
                        onValueChange = onArtistChanged,
                        label = { Text("Artista") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetrySearch,
                        enabled = !state.loading && state.queryTitle.trim().isNotEmpty(),
                    ) {
                        Text("Buscar")
                    }
                }

                if (state.candidates.size > 1) {
                    Text(
                        text = "Versiones encontradas (${state.candidates.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.candidates.size) { index ->
                            val item = state.candidates[index]
                            val durationLabel = item.durationSec?.let { formatDuration(it * 1_000L) } ?: "Sin duración"
                            val typeLabel = if (!item.syncedLyrics.isNullOrBlank()) "Sincronizada" else "Texto"
                            val albumSuffix = item.albumName?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                            GlassChoice(
                                label = "$durationLabel · $typeLabel$albumSuffix",
                                selected = index == state.selectedCandidateIndex,
                                onClick = { onSelectCandidate(index) },
                            )
                        }
                    }
                }

                if (state.result != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChoice(
                            label = "Sincronizada (.lrc)",
                            selected = state.selectedMode == LyricsMode.SYNCED,
                            onClick = { onSelectMode(LyricsMode.SYNCED) },
                        )
                        GlassChoice(
                            label = "Texto plano",
                            selected = state.selectedMode == LyricsMode.PLAIN,
                            onClick = { onSelectMode(LyricsMode.PLAIN) },
                        )
                    }
                }

                when {
                    state.loading -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator()
                            Text("Buscando letra en LRCLIB…")
                        }
                    }
                    state.searchError != null -> Text(
                        text = state.searchError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    !state.displayedLyrics.isNullOrBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = state.displayedLyrics.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                state.embedMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (copiedNotice) {
                    Text(
                        text = "Letra copiada al portapapeles.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val lyrics = state.displayedLyrics
                if (!lyrics.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Letra", lyrics))
                            copiedNotice = true
                        },
                    ) {
                        Text("Copiar")
                    }
                    if (saveLrcEnabled) {
                        TextButton(onClick = onSaveLrc) {
                            Text("Guardar .lrc")
                        }
                    }
                    if (state.trackUri != null) {
                        TextButton(
                            onClick = onEmbed,
                            enabled = !state.embedding,
                        ) {
                            Text(if (state.embedding) "Incrustando…" else "Incrustar")
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}
