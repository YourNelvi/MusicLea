package com.musiclea.app.ui.home

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.data.engine.readJarText
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.AudioStream
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.session.WebLoginProviders
import com.musiclea.app.ui.session.WebLoginDialog
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.model.IN_FLIGHT_STATES
import com.musiclea.app.domain.repository.DuplicateDecision
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.ui.components.DownloadArtwork
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.GlassContainer
import com.musiclea.app.ui.components.GlassItemShape
import com.musiclea.app.ui.components.GlassLabelShape
import com.musiclea.app.ui.components.GlassMainShape
import com.musiclea.app.ui.components.label
import com.musiclea.app.ui.downloads.downloadRow
import com.musiclea.app.ui.downloads.formatDuration
import com.musiclea.app.ui.theme.MusicLeaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun HomeRoute(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
    catalogViewModel: MusicCatalogViewModel = koinViewModel(),
    sharedLink: String? = null,
    onSharedLinkHandled: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val catalogState by catalogViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // The jar the user picks is read off the main thread and stored for the service the notice
    // named. The target is remembered because the picker answers later, and by then the link may
    // have changed: a jar picked for Instagram never lands in another service's jar.
    var importTarget by rememberSaveable { mutableStateOf<CookieStoreId?>(null) }
    var webLoginTarget by rememberSaveable { mutableStateOf<CookieStoreId?>(null) }
    var audioSource by rememberSaveable { mutableStateOf(AudioSource.LINK) }
    var catalogLogin by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(audioSource) {
        if (audioSource == AudioSource.CATALOG) {
            catalogViewModel.refreshSession()
        }
    }
    val cookiePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = importTarget
        importTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readJarText() }
                }.getOrNull()
            }
            // The link may have changed while the picker was open; the jar belongs to the service
            // the notice named at that moment, and nowhere else.
            if (viewModel.uiState.value.sessionService == target) {
                viewModel.onImportCookies(text)
            }
        }
    }

    Box {
        HomeScreen(
            state = state,
            onUrlChange = viewModel::onUrlChange,
            onPaste = { readClipboardText(context)?.let(viewModel::onUrlChange) },
            onDownload = viewModel::onDownload,
            onDownloadAudio = viewModel::onDownloadAudio,
            onCancel = viewModel::onCancel,
            onFormatChange = viewModel::onFormatChange,
            onQualityChange = viewModel::onQualityChange,
            onStreamChange = viewModel::onStreamChange,
            onModeChange = viewModel::onModeChange,
            onVideoQualityChange = viewModel::onVideoQualityChange,
            onListSubtitles = viewModel::onListSubtitles,
            onSubtitleChange = viewModel::onSubtitleChange,
            onOpenPlaylistPicker = viewModel::onOpenPlaylistPicker,
            onOpenSearchConfigSheet = viewModel::onOpenSearchConfigSheet,
            onOpenSettings = onOpenSettings,
            audioSource = audioSource,
            onAudioSourceChange = { audioSource = it },
            audioCatalogContent = {
                MusicCatalogSection(
                    state = catalogState,
                    onTabChange = catalogViewModel::onTabChange,
                    onSearchFilterChange = catalogViewModel::onSearchFilterChange,
                    onQueryChange = catalogViewModel::onQueryChange,
                    onSearch = catalogViewModel::onSearch,
                    onDownloadSong = catalogViewModel::onDownloadSong,
                    onLoadPlaylists = catalogViewModel::onLoadPlaylists,
                    onOpenPlaylist = { url ->
                        audioSource = AudioSource.LINK
                        viewModel.onModeChange(HomeMode.AUDIO)
                        viewModel.onUrlChange(url)
                    },
                    onLogin = {
                        catalogLogin = true
                        webLoginTarget = CookieStoreId.YOUTUBE_MUSIC
                    },
                )
            },
            onImportCookies = {
                state.sessionService?.let { service ->
                    importTarget = service
                    cookiePicker.launch(arrayOf("*/*"))
                }
            },
            onWebLogin = {
                state.sessionService?.let { service ->
                    if (WebLoginProviders.isSupported(service)) {
                        webLoginTarget = service
                    }
                }
            },
            modifier = modifier,
        )

        // A link handed over by another app enters the field only after the user says yes. It is
        // not downloaded either: confirming just fills the field, as if it had been pasted.
        sharedLink?.let { link ->
            SharedLinkDialog(
                link = link,
                onAccept = {
                    viewModel.onUrlChange(link)
                    onSharedLinkHandled()
                },
                onDismiss = onSharedLinkHandled,
            )
        }

        webLoginTarget?.let { target ->
            val config = WebLoginProviders.configFor(target)
            if (config != null) {
                WebLoginDialog(
                    config = config,
                    onCookiesCaptured = { netscapeJar ->
                        if (catalogLogin) {
                            catalogViewModel.onSessionCaptured(netscapeJar)
                        } else if (viewModel.uiState.value.sessionService == target) {
                            viewModel.onImportCookies(netscapeJar)
                        }
                        catalogLogin = false
                        webLoginTarget = null
                    },
                    onDismiss = {
                        catalogLogin = false
                        webLoginTarget = null
                    },
                )
            }
        }

        state.duplicate?.let { decision ->
            DuplicateDialog(
                decision = decision,
                step = state.duplicateStep,
                waiting = state.duplicateWaiting,
                onConfirm = viewModel::onDuplicateConfirmed,
                onAction = { resolution, all -> viewModel.onDuplicateAction(resolution, all) },
                onDismiss = { all -> viewModel.onDuplicateDismissed(all) },
            )
        }

        state.playlistPicker?.let { playlist ->
            PlaylistSelectionDialog(
                playlist = playlist,
                selectedIds = state.selectedPlaylistEntryIds,
                onToggleEntry = viewModel::onTogglePlaylistEntry,
                onSelectAll = viewModel::onSelectAllPlaylistEntries,
                onClearAll = viewModel::onClearPlaylistSelection,
                onDownloadSelected = viewModel::onDownloadSelectedPlaylistEntries,
                onDownloadAll = viewModel::onDownloadAllPlaylistEntries,
                onDismiss = viewModel::onDismissPlaylistPicker,
            )
        }

        if (state.mode == HomeMode.VIDEO && state.searchConfigSheet.visible) {
            SearchConfigBottomSheet(
                state = state,
                onDownloadTypeChange = viewModel::onSearchDownloadTypeChange,
                onFormatSelectionChange = viewModel::onSearchFormatSelectionChange,
                onVideoQualityChange = viewModel::onVideoQualityChange,
                onFormatChange = viewModel::onFormatChange,
                onQualityChange = viewModel::onQualityChange,
                onStreamChange = viewModel::onStreamChange,
                onEmbedSubtitlesChange = viewModel::onSearchEmbedSubtitlesChange,
                onSubtitleChange = viewModel::onSubtitleChange,
                onListSubtitles = viewModel::onListSubtitles,
                onStartDownload = viewModel::onStartConfiguredSearchDownload,
                onDismiss = viewModel::onDismissSearchConfigSheet,
            )
        }
    }
}

/**
 * Pre-download configuration bottom sheet shown when a link is resolved in BUSCAR.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SearchConfigBottomSheet(
    state: HomeUiState,
    onDownloadTypeChange: (HomeMode) -> Unit,
    onFormatSelectionChange: (SearchFormatSelection) -> Unit,
    onVideoQualityChange: (VideoQuality) -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onStreamChange: (String?) -> Unit,
    onEmbedSubtitlesChange: (Boolean) -> Unit,
    onSubtitleChange: (String?) -> Unit,
    onListSubtitles: () -> Unit,
    onStartDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val config = state.searchConfigSheet
    val isCustom = config.formatSelection == SearchFormatSelection.CUSTOM

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Configurar antes de la descarga",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Configurar esta descarga",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (state.preview as? ResolvedLink.Track)?.let { track ->
                TrackPreviewCard(source = track.source)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tipo de descarga",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val types = listOf(HomeMode.AUDIO to "Audio", HomeMode.VIDEO to "Vídeo")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    types.forEachIndexed { index, (type, label) ->
                        SegmentedButton(
                            selected = config.downloadType == type,
                            onClick = { onDownloadTypeChange(type) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = types.size,
                            ),
                            label = { Text(label) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Selección de formato",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChoice(
                        label = "Automática",
                        selected = config.formatSelection == SearchFormatSelection.AUTOMATIC,
                        onClick = { onFormatSelectionChange(SearchFormatSelection.AUTOMATIC) },
                    )
                    GlassChoice(
                        label = "Personalizada",
                        selected = config.formatSelection == SearchFormatSelection.CUSTOM,
                        onClick = { onFormatSelectionChange(SearchFormatSelection.CUSTOM) },
                    )
                }
            }

            if (isCustom) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Preferencia del formato",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (config.downloadType == HomeMode.VIDEO) {
                        VideoQualityChooser(
                            qualities = state.videoQualities,
                            selected = state.selectedVideoQuality,
                            cap = state.options.resolutionCap,
                            onSelect = onVideoQualityChange,
                        )
                    } else {
                        FormatGrid(
                            selected = state.options.format,
                            onSelect = onFormatChange,
                        )
                        QualityRow(
                            options = state.options,
                            onSelect = onQualityChange,
                        )
                        val streams = (state.preview as? ResolvedLink.Track)?.source?.audioStreams.orEmpty()
                        if (streams.isNotEmpty()) {
                            SourceQualityChooser(
                                streams = streams,
                                format = state.options.format,
                                selectedId = state.chosenStreamId,
                                onSelect = onStreamChange,
                            )
                        }
                    }
                }
            }

            if (config.downloadType == HomeMode.VIDEO && state.options.downloadSubtitles) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ajustes adicionales",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChoice(
                            label = "Descargar subtítulos",
                            selected = config.embedSubtitles,
                            onClick = { onEmbedSubtitlesChange(!config.embedSubtitles) },
                        )
                    }
                    if (config.embedSubtitles) {
                        SubtitleChooser(
                            tracks = state.subtitles,
                            selected = state.selectedSubtitleLanguage,
                            listed = state.subtitlesListed,
                            loading = state.subtitlesLoading,
                            onList = onListSubtitles,
                            onSelect = onSubtitleChange,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = GlassMainShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = onStartDownload,
                    shape = GlassMainShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Iniciar descarga")
                }
            }
        }
    }
}

@Composable
internal fun PlaylistSelectionDialog(
    playlist: ResolvedPlaylist,
    selectedIds: Set<String>,
    onToggleEntry: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onDownloadSelected: () -> Unit,
    onDownloadAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val total = playlist.entries.size
    val selectedCount = playlist.entries.count { it.sourceId in selectedIds }
    val allSelected = selectedCount == total

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = playlist.title ?: "Playlist",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$selectedCount de $total seleccionadas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = onSelectAll) {
                        Text("Todas")
                    }
                    TextButton(onClick = onClearAll) {
                        Text("Ninguna")
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = playlist.entries,
                        key = { entry -> "${entry.index}-${entry.sourceId}" },
                    ) { entry ->
                        val checked = entry.sourceId in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleEntry(entry.sourceId) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleEntry(entry.sourceId) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.index}. ${entry.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = listOfNotNull(
                                    entry.artist?.takeIf { it.isNotBlank() },
                                    entry.durationMs?.takeIf { it > 0 }?.let(::formatDuration),
                                ).joinToString(" · ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (allSelected) {
                TextButton(
                    onClick = onDownloadAll,
                    enabled = total > 0,
                ) {
                    Text("Descargar todas ($total)")
                }
            } else {
                TextButton(
                    onClick = onDownloadSelected,
                    enabled = selectedCount > 0,
                ) {
                    Text("Descargar ($selectedCount)")
                }
            }
        },
        dismissButton = {
            Row {
                if (!allSelected) {
                    TextButton(onClick = onDownloadAll) {
                        Text("Todas ($total)")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        },
    )
}

/**
 * Asks before a link shared by another app fills the field.
 *
 * The dialog says what the link is and that nothing goes down until the user starts it, so the
 * share sheet of another app can never start a download on its own.
 */
@Composable
internal fun SharedLinkDialog(
    link: String,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Abrir enlace compartido?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = link,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "No se descargará nada hasta que toques INICIAR DESCARGA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text("Usar enlace") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

/**
 * What the screen says when the link needs a session, and the way out of it.
 *
 * The offer names the service the link belongs to, because a jar belongs to one service and is
 * useless for another one. A link on a service the app does not know offers nothing: the app
 * never lends another platform's jar to a link it does not own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionNotice(
    state: HomeUiState,
    onImportCookies: () -> Unit,
    onWebLogin: () -> Unit,
) {
    val notice = state.sessionNotice ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = notice,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.sessionService?.let { service ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (WebLoginProviders.isSupported(service)) {
                    TextButton(onClick = onWebLogin) {
                        Text(
                            if (state.sessionNeedsReauth) {
                                "Iniciar sesión de nuevo en ${service.displayName}"
                            } else {
                                "Iniciar sesión en ${service.displayName}"
                            },
                        )
                    }
                }
                TextButton(onClick = onImportCookies) {
                    Text("Importar cookies para ${service.displayName}")
                }
            }
        }
    }
}

/**
 * The two questions a song already in the collection has to answer.
 *
 * They are asked in order because they are not the same question: the first one is about wanting
 * a second download at all, and only then does replacing the old file become a real option.
 */
@Composable
private fun DuplicateDialog(
    decision: DuplicateDecision,
    step: DuplicateStep,
    waiting: Int,
    onConfirm: () -> Unit,
    onAction: (DuplicateResolution, Boolean) -> Unit,
    onDismiss: (Boolean) -> Unit,
) {
    // The answer can go to every question that is waiting, so a playlist of songs already in the
    // collection is settled once instead of once per song.
    var applyToAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onDismiss(applyToAll) },
        title = {
            Text(
                text = if (step == DuplicateStep.CONFIRM) {
                    "Ya está en tu colección"
                } else {
                    "¿Conservar el archivo?"
                },
            )
        },
        text = {
            Column {
                Text(
                    text = if (step == DuplicateStep.CONFIRM) {
                        "\"${decision.title}\" ya fue descargado. ¿Descargar de nuevo?"
                    } else {
                        "¿Reemplazar la copia existente o conservar ambos archivos?"
                    },
                )
                if (waiting > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Checkbox(checked = applyToAll, onCheckedChange = { applyToAll = it })
                        Text(text = "Aplicar a las $waiting repetidas")
                    }
                }
            }
        },
        confirmButton = {
            if (step == DuplicateStep.CONFIRM) {
                TextButton(onClick = onConfirm) { Text("Descargar de nuevo") }
            } else {
                TextButton(onClick = { onAction(DuplicateResolution.REPLACE, applyToAll) }) {
                    Text("Reemplazar")
                }
            }
        },
        dismissButton = {
            if (step == DuplicateStep.CHOOSE) {
                Row {
                    TextButton(onClick = { onAction(DuplicateResolution.KEEP_BOTH, applyToAll) }) {
                        Text("Conservar ambos")
                    }
                    TextButton(onClick = { onDismiss(applyToAll) }) { Text("Cancelar") }
                }
            } else {
                TextButton(onClick = { onDismiss(applyToAll) }) { Text("Cancelar") }
            }
        },
    )
}

/**
 * The command center: one link, one button, and the choices that decide what the file is. A
 * glass switch above them picks the kind of download, and each section draws its own field,
 * its own choices and its own button.
 *
 * The format grid and the quality row sit on the screen instead of behind a sheet because they
 * are the decisions the app has, and reading them at a glance is cheaper than opening a panel to
 * find out what will be produced. The button stays the last thing before the download that is
 * already running, so the eye never has to hunt for it.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onStreamChange: (String?) -> Unit,
    onModeChange: (HomeMode) -> Unit,
    onVideoQualityChange: (VideoQuality) -> Unit,
    onOpenSettings: () -> Unit,
    onDownloadAudio: () -> Unit = {},
    onImportCookies: () -> Unit = {},
    onWebLogin: () -> Unit = {},
    onListSubtitles: () -> Unit = {},
    onSubtitleChange: (String?) -> Unit = {},
    onOpenPlaylistPicker: () -> Unit = {},
    onOpenSearchConfigSheet: () -> Unit = {},
    audioSource: AudioSource = AudioSource.LINK,
    onAudioSourceChange: (AudioSource) -> Unit = {},
    audioCatalogContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val mode = state.mode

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
                    text = "SoundReel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when (mode) {
                        HomeMode.AUDIO -> "Solo enlaces de YouTube Music; el audio se guardará en tu música."
                        HomeMode.VIDEO -> "Pega un enlace para ver su información y elegir cómo descargarlo."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Configuración",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ModeSwitch(selected = mode, onSelect = onModeChange)

        when (mode) {
            HomeMode.AUDIO -> {
                if (audioCatalogContent != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioSource.entries.forEach { source ->
                            GlassChoice(
                                label = source.label,
                                selected = audioSource == source,
                                onClick = { onAudioSourceChange(source) },
                            )
                        }
                    }
                }
                if (audioSource == AudioSource.CATALOG && audioCatalogContent != null) {
                    audioCatalogContent()
                } else {
                    AudioCommandCenter(
                        state = state,
                        onUrlChange = onUrlChange,
                        onPaste = onPaste,
                        onDownload = onDownload,
                        onFormatChange = onFormatChange,
                        onQualityChange = onQualityChange,
                        onStreamChange = onStreamChange,
                        onImportCookies = onImportCookies,
                        onWebLogin = onWebLogin,
                        onOpenPlaylistPicker = onOpenPlaylistPicker,
                    )
                }
            }

            HomeMode.VIDEO -> VideoCommandCenter(
                state = state,
                onUrlChange = onUrlChange,
                onPaste = onPaste,
                onDownload = onDownload,
                onDownloadAudio = onDownloadAudio,
                onVideoQualityChange = onVideoQualityChange,
                onImportCookies = onImportCookies,
                onWebLogin = onWebLogin,
                onListSubtitles = onListSubtitles,
                onSubtitleChange = onSubtitleChange,
                onOpenPlaylistPicker = onOpenPlaylistPicker,
                onOpenSearchConfigSheet = onOpenSearchConfigSheet,
            )
        }

        state.current?.let { download ->
            DownloadStatusCard(download = download, progress = state.progress, onCancel = onCancel)
        }
    }
}

/**
 * The one control that says which kind of download the screen is set up for.
 *
 * It is a plain two-option glass control, not a Material segmented button, so it keeps the same
 * bevel and lime fill as every other choice on this screen. Audio is the whole product today, so
 * the switch never pretends otherwise: choosing Video opens a panel that says what is next instead
 * of a field that would refuse the links a video user pastes.
 */
@Composable
private fun ModeSwitch(
    selected: HomeMode,
    onSelect: (HomeMode) -> Unit,
) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HomeMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(GlassItemShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(mode) },
                        )
                        .semantics { contentDescription = mode.description }
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 1.sp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/**
 * Everything the audio download needs: the link, what the link points at, and the two choices that
 * decide the file. It is one composable so the mode switch can hand the screen over to the video
 * panel without leaving a half-drawn command center behind.
 */
@Composable
private fun AudioCommandCenter(
    state: HomeUiState,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDownload: () -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onStreamChange: (String?) -> Unit,
    onImportCookies: () -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onWebLogin: () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UrlConsole(
            value = state.url,
            onValueChange = onUrlChange,
            onPaste = onPaste,
            onGo = onDownload,
            placeholder = "Pega un enlace de YouTube Music",
        )

        state.rejection?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        // The content asked for a session the user has not configured yet. It is not an error:
        // the link stays in the field and the app keeps working on everything else.
        SessionNotice(
            state = state,
            onImportCookies = onImportCookies,
            onWebLogin = onWebLogin,
        )

        // The first read of a process starts the engine, so the card can take half a minute. The
        // line says the app is working instead of leaving the field looking dead.
        if (state.previewReading && state.preview == null) {
            Text(
                text = "Leyendo el enlace…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.preview?.let { preview ->
            when (preview) {
                is ResolvedLink.Track -> {
                    TrackPreviewCard(source = preview.source)
                    if (state.options.askQualityOnPaste && preview.source.audioStreams.isNotEmpty()) {
                        SourceQualityChooser(
                            streams = preview.source.audioStreams,
                            format = state.options.format,
                            selectedId = state.chosenStreamId,
                            onSelect = onStreamChange,
                        )
                    }
                }

                // A playlist holds one format list per song, so there is no single stream to pin
                // here; the quality profile still applies to every entry.
                is ResolvedLink.Playlist -> PlaylistPreviewCard(
                    playlist = preview.playlist,
                    onSelectTracks = onOpenPlaylistPicker,
                )
            }
        }

        FormatGrid(
            selected = state.options.format,
            onSelect = onFormatChange,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "CALIDAD",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            QualityRow(
                options = state.options,
                onSelect = onQualityChange,
            )
        }

        Button(
            onClick = onDownload,
            enabled = state.url.isNotBlank(),
            shape = GlassMainShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            Text(
                text = "INICIAR DESCARGA",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.sp,
            )
        }
    }
}

/**
 * Everything the video download needs: the link, what the link points at, and the quality the
 * user picks.
 *
 * It is a section of its own, not a panel on top of the audio one: a video is asked for in a
 * different way, it carries a different choice and it lands in a different collection. The
 * audio choices do not show here, because none of them decides what a video file is.
 */
@Composable
private fun VideoCommandCenter(
    state: HomeUiState,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDownload: () -> Unit,
    onDownloadAudio: () -> Unit,
    onVideoQualityChange: (VideoQuality) -> Unit,
    onImportCookies: () -> Unit,
    onListSubtitles: () -> Unit,
    onSubtitleChange: (String?) -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onOpenSearchConfigSheet: () -> Unit,
    onWebLogin: () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        UrlConsole(
            value = state.url,
            onValueChange = onUrlChange,
            onPaste = onPaste,
            onGo = onDownload,
        )

        state.rejection?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        // The content asked for a session the user has not configured yet. It is not an error:
        // the link stays in the field and the app keeps working on everything else.
        SessionNotice(
            state = state,
            onImportCookies = onImportCookies,
            onWebLogin = onWebLogin,
        )

        if (state.previewReading && state.preview == null) {
            Text(
                text = "Leyendo el enlace…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.preview?.let { preview ->
            when (preview) {
                is ResolvedLink.Track -> {
                    TrackPreviewCard(source = preview.source)
                    TextButton(onClick = onOpenSearchConfigSheet) {
                        Text("Configurar antes de la descarga")
                    }
                    VideoQualityChooser(
                        qualities = state.videoQualities,
                        selected = state.selectedVideoQuality,
                        cap = state.options.resolutionCap,
                        onSelect = onVideoQualityChange,
                    )
                    if (state.options.downloadSubtitles) {
                        SubtitleChooser(
                            tracks = state.subtitles,
                            selected = state.selectedSubtitleLanguage,
                            listed = state.subtitlesListed,
                            loading = state.subtitlesLoading,
                            onList = onListSubtitles,
                            onSelect = onSubtitleChange,
                        )
                    }
                }

                // A list holds no format list of its own, so there is no quality to pin: every
                // entry takes the best one the source sends under the ceiling.
                is ResolvedLink.Playlist -> PlaylistPreviewCard(
                    playlist = preview.playlist,
                    onSelectTracks = onOpenPlaylistPicker,
                )
            }
        }

        Button(
            onClick = onDownload,
            enabled = state.url.isNotBlank(),
            shape = GlassMainShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            Text(
                text = "INICIAR DESCARGA",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.sp,
            )
        }

        OutlinedButton(
            onClick = onDownloadAudio,
            enabled = state.url.isNotBlank(),
            shape = GlassMainShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(
                text = "DESCARGAR SOLO AUDIO",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.sp,
            )
        }
    }
}

/**
 * The video qualities this link really has, offered before anything is downloaded.
 *
 * The list is what the engine reported for this link, so the app never claims a resolution it
 * did not find. The ceiling in the settings decides the last one on offer, and the best one
 * under it starts selected: reading the list is a choice, not a step the user has to make.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoQualityChooser(
    qualities: List<VideoQuality>,
    selected: VideoQuality?,
    cap: ResolutionCap,
    onSelect: (VideoQuality) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "CALIDAD DE VIDEO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (qualities.isEmpty()) {
            Text(
                text = "Este enlace no tiene una pista de video legible.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            qualities.forEach { quality ->
                GlassChoice(
                    label = quality.label,
                    selected = quality.formatId == selected?.formatId,
                    onClick = { onSelect(quality) },
                )
            }
        }
        Text(
            text = "Se ofrecen las calidades reales del enlace, hasta ${cap.label()}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The subtitle languages this link has, asked for only when the user wants them.
 *
 * Listing the subtitles is a second read of the source, so the section starts with a button
 * instead of paying for it with every preview. Only the language picked here is embedded in the
 * next video download; with the setting off the section is not drawn at all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleChooser(
    tracks: List<SubtitleTrack>,
    selected: String?,
    listed: Boolean,
    loading: Boolean,
    onList: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "SUBTÍTULOS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            loading -> {
                Text(
                    text = "Buscando subtítulos…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            !listed -> {
                TextButton(onClick = onList) {
                    Text("Buscar subtítulos")
                }
            }

            tracks.isEmpty() -> {
                Text(
                    text = "Este enlace no tiene subtítulos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChoice(
                        label = "Desactivado",
                        selected = selected == null,
                        onClick = { onSelect(null) },
                    )
                    tracks.forEach { track ->
                        GlassChoice(
                            label = track.label(),
                            selected = track.language == selected,
                            onClick = { onSelect(track.language) },
                        )
                    }
                }
                Text(
                    text = "Solo se incrustará el idioma seleccionado en el video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A subtitle track as a short label: its readable name when the source gave one. */
private fun SubtitleTrack.label(): String = when {
    automatic -> "${name ?: language} (auto)"
    else -> name ?: language
}

/**
 * The link console: a glass field that lights its border while it has the keyboard, and a PASTE
 * action that lives inside it so the two halves of "put a link here" are one object.
 */
@Composable
private fun UrlConsole(
    value: String,
    onValueChange: (String) -> Unit,
    onPaste: () -> Unit,
    onGo: () -> Unit,
    placeholder: String = "Pega un enlace",
) {
    var focused by remember { mutableStateOf(false) }

    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        selected = focused,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { field ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        field()
                    }
                },
            )

            Button(
                onClick = onPaste,
                shape = GlassLabelShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp),
            ) {
                Text(
                    text = "PEGAR",
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

/**
 * The two containers the engine can actually produce.
 *
 * The subtitle says what each one is, because neither is a conversion: both keep the source audio
 * and only change the wrapper it travels in.
 */
@Composable
private fun FormatGrid(
    selected: AudioFormat,
    onSelect: (AudioFormat) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AudioFormat.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { format ->
                    FormatTile(
                        format = format,
                        selected = format == selected,
                        onSelect = { onSelect(format) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatTile(
    format: AudioFormat,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassContainer(
        modifier = modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onSelect,
        ),
        shape = GlassItemShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        selected = selected,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = format.label().uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = format.technical(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The ceiling on what the source is allowed to send.
 *
 * Every profile applies to every format, so the row is never disabled. The labels are numbers,
 * not promises: a target above the source ceiling keeps the source instead of encoding up to it.
 */
@Composable
private fun QualityRow(
    options: DownloadOptions,
    onSelect: (AudioQuality) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AudioQuality.entries.forEach { quality ->
            val selected = quality == options.quality

            GlassContainer(
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = { onSelect(quality) },
                ),
                shape = GlassLabelShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                selected = selected,
            ) {
                Text(
                    text = quality.label(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

private fun AudioFormat.technical(): String = when (this) {
    AudioFormat.OPUS -> "OGG · NATIVO"
    AudioFormat.M4A -> "AAC · NATIVO"
}

/**
 * The audio the source reports for this link, offered before anything is downloaded.
 *
 * The link was already read to draw the card, so the streams cost nothing extra: they are the
 * same answer the download would use. Picking one pins the exact stream; AUTO leaves the choice to
 * the engine and is the default, because the source usually offers one stream per codec and the
 * app already prefers the matching one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceQualityChooser(
    streams: List<AudioStream>,
    format: AudioFormat,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "CALIDAD DE FUENTE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChoice(
                label = "AUTO",
                selected = selectedId == null,
                onClick = { onSelect(null) },
            )
            streams.forEach { stream ->
                GlassChoice(
                    label = stream.label(),
                    selected = stream.formatId == selectedId,
                    onClick = { onSelect(stream.formatId) },
                )
            }
        }
        Text(
            text = streams.planNote(format, selectedId),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A stream as a short label: the codec, and what the source says it carries. */
private fun AudioStream.label(): String =
    bitrateKbps?.let { "${codec.uppercase()} · $it kbps" } ?: codec.uppercase()

/**
 * What the chosen stream will cost.
 *
 * Pinning a stream is not the same as asking for a container: the file is only copied when the
 * codec already matches the format, and re-encoded otherwise. Saying which one will happen is the
 * difference between a choice and a surprise.
 */
private fun List<AudioStream>.planNote(format: AudioFormat, selectedId: String?): String {
    val chosen = firstOrNull { it.formatId == selectedId }
        ?: return "La app copia el mejor flujo de audio que ofrece la fuente."
    val copied = when (format) {
        AudioFormat.OPUS -> chosen.codec == "opus"
        AudioFormat.M4A -> chosen.codec == "aac"
    }
    return if (copied) {
        "Se copia directo sin recodificar."
    } else {
        "El flujo de origen es ${chosen.codec.uppercase()}; se recodificará a ${format.label()}."
    }
}

/**
 * What the link points at, read before anything travels to the collection.
 *
 * The card answers the two questions a downloader usually answers only after the file exists: who
 * made this, and how long is it. It carries no album, because the source reports none and the app
 * stamps its own on publish, so a row here would promise metadata the file will not have.
 */
@Composable
private fun TrackPreviewCard(source: ResolvedSource) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DownloadArtwork(
                url = source.thumbnailUrl,
                state = DownloadState.QUEUED,
                label = "Carátula",
                size = 64.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = source.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    source.artist?.takeIf { it.isNotBlank() }?.let { artist ->
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    source.durationMs?.takeIf { it > 0 }?.let { duration ->
                        Text(
                            text = formatDuration(duration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * What a playlist link shows: how it is called and how many songs it holds.
 *
 * The card carries no cover, because the listing reports one per song and none for the list
 * itself, and no single artist for the same reason.
 */
@Composable
private fun PlaylistPreviewCard(
    playlist: ResolvedPlaylist,
    onSelectTracks: () -> Unit,
) {
    GlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = playlist.title ?: "Playlist",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (playlist.entries.size == 1) {
                        "1 canción"
                    } else {
                        "${playlist.entries.size} canciones"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (playlist.entries.isNotEmpty()) {
                TextButton(onClick = onSelectTracks) {
                    Text("Seleccionar")
                }
            }
        }
    }
}

/**
 * The one download the screen follows.
 *
 * The card is raised to a higher tone than the setup, because it is the thing that is happening
 * right now; a finished one stays on the same tone and only changes its mark.
 */
@Composable
private fun DownloadStatusCard(
    download: Download,
    progress: Float,
    onCancel: () -> Unit,
) {
    val row = downloadRow(download, progress)
    val failed = row.state == DownloadState.FAILED
    val cancellable = row.state in IN_FLIGHT_STATES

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
                when (row.state) {
                    DownloadState.DOWNLOADING -> LinearProgressIndicator(
                        progress = { row.progress ?: 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(6.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )

                    DownloadState.QUEUED,
                    DownloadState.INSPECTING,
                    DownloadState.POST_PROCESSING,
                    -> LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(6.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )

                    else -> Unit
                }
                // The facts of the attempt: the quality it was produced with and the day it was
                // made. They are the same in every section of the queue.
                val facts = listOfNotNull(row.quality, row.date).joinToString(" · ")
                if (facts.isNotEmpty()) {
                    Text(
                        text = facts,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (cancellable) {
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancelar descarga",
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
            onPaste = {},
            onDownload = {},
            onCancel = {},
            onFormatChange = {},
            onQualityChange = {},
            onStreamChange = {},
            onModeChange = {},
            onVideoQualityChange = {},
            onOpenSettings = {},
        )
    }
}
