package com.musiclea.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.data.engine.cleanArtist
import com.musiclea.app.data.engine.cleanTitle
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.lyrics.EmbedOutcome
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.lyrics.LyricsResult
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.repository.LibraryRepository
import com.musiclea.app.domain.settings.DownloadSettings
import com.musiclea.app.platform.PowerampLyricsRequest
import com.musiclea.app.ui.library.LibraryPermissionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LyricsSort(val label: String) {
    RECENT("Recientes"),
    TITLE("Canción"),
    ARTIST("Artista"),
    SIZE("Peso"),
}

data class LyricsFolderGroup(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val totalBytes: Long,
    val latestActivityMs: Long,
)

data class LyricsSheetState(
    val trackUri: String? = null,
    val trackDurationMs: Long = 0L,
    val queryTitle: String = "",
    val queryArtist: String = "",
    val candidates: List<LyricsResult> = emptyList(),
    val selectedCandidateIndex: Int = 0,
    val selectedMode: LyricsMode = LyricsMode.SYNCED,
    val loading: Boolean = false,
    val searchError: String? = null,
    val embedding: Boolean = false,
    val embedMessage: String? = null,
    val needsWritePermissionUri: String? = null,
) {
    val result: LyricsResult?
        get() = candidates.getOrNull(selectedCandidateIndex)

    val displayedLyrics: String?
        get() = result?.pick(selectedMode)
}

data class LyricsUiState(
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val tracks: List<Track> = emptyList(),
    val visibleTracks: List<Track> = emptyList(),
    val folders: List<LyricsFolderGroup> = emptyList(),
    val showFolders: Boolean = true,
    val selectedFolder: String? = null,
    val sort: LyricsSort = LyricsSort.RECENT,
    val filterQuery: String = "",
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
    val manualTitle: String = "",
    val manualArtist: String = "",
    val saveLrcEnabled: Boolean = false,
    val activeSheet: LyricsSheetState? = null,
)

private data class LyricsControlState(
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val showFolders: Boolean = true,
    val selectedFolder: String? = null,
    val sort: LyricsSort = LyricsSort.RECENT,
    val filterQuery: String = "",
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
    val manualTitle: String = "",
    val manualArtist: String = "",
    val saveLrcEnabled: Boolean = false,
    val activeSheet: LyricsSheetState? = null,
)

private const val UNKNOWN_FOLDER = "Otras canciones"

class LyricsViewModel(
    private val repository: LibraryRepository,
    private val lyricsProvider: LyricsProvider,
    private val lyricsEmbedder: LyricsEmbedder,
    private val settings: DownloadSettings,
) : ViewModel() {

    private val controls = MutableStateFlow(LyricsControlState())
    private var searchGeneration = 0L

    val uiState: StateFlow<LyricsUiState> = combine(
        repository.observeTracks(),
        controls,
        settings.options,
    ) { tracks, state, downloadOptions ->
        val query = state.filterQuery.trim()
        val folderFiltered = state.selectedFolder?.let { folder ->
            tracks.filter { trackFolder(it) == folder }
        } ?: tracks
        val queryFiltered = if (query.isEmpty()) {
            folderFiltered
        } else {
            folderFiltered.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    (track.album?.contains(query, ignoreCase = true) == true) ||
                    (track.folder?.contains(query, ignoreCase = true) == true)
            }
        }
        val sortedTracks = sortTracks(queryFiltered, state.sort)
        val folderGroups = buildFolders(tracks, state.sort)

        LyricsUiState(
            permission = state.permission,
            tracks = tracks,
            visibleTracks = sortedTracks,
            folders = folderGroups,
            showFolders = state.showFolders,
            selectedFolder = state.selectedFolder,
            sort = state.sort,
            filterQuery = state.filterQuery,
            isScanning = state.isScanning,
            scanFailed = state.scanFailed,
            manualTitle = state.manualTitle,
            manualArtist = state.manualArtist,
            saveLrcEnabled = downloadOptions.saveLrcFile,
            activeSheet = state.activeSheet,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LyricsUiState(),
    )

    fun onPermissionChanged(granted: Boolean) {
        val next = if (granted) LibraryPermissionState.Granted else LibraryPermissionState.Denied
        val previous = controls.value.permission
        controls.update { it.copy(permission = next) }
        if (granted && previous != LibraryPermissionState.Granted) {
            refreshTracks()
        }
    }

    fun onRescan() {
        if (controls.value.permission == LibraryPermissionState.Granted) {
            refreshTracks()
        }
    }

    fun onFilterQueryChanged(query: String) {
        controls.update { it.copy(filterQuery = query) }
    }

    fun onSortChange(sort: LyricsSort) {
        controls.update { it.copy(sort = sort) }
    }

    fun onShowFoldersChange(showFolders: Boolean) {
        controls.update {
            it.copy(
                showFolders = showFolders,
                selectedFolder = if (showFolders) it.selectedFolder else null,
            )
        }
    }

    fun onSelectFolder(folder: String?) {
        controls.update { it.copy(selectedFolder = folder) }
    }

    fun onManualTitleChanged(title: String) {
        controls.update { it.copy(manualTitle = title) }
    }

    fun onManualArtistChanged(artist: String) {
        controls.update { it.copy(manualArtist = artist) }
    }

    fun onSearchManual() {
        val title = controls.value.manualTitle.trim()
        if (title.isEmpty()) return
        val artist = controls.value.manualArtist.trim()
        openAndSearch(
            trackUri = null,
            trackDurationMs = 0L,
            title = title,
            artist = artist,
        )
    }

    fun onTrackSelected(track: Track) {
        val queryTitle = cleanTitle(track.title).ifBlank { track.title }
        val queryArtist = cleanArtist(track.artist).ifBlank { track.artist }
        openAndSearch(
            trackUri = track.uri,
            trackDurationMs = track.durationMs,
            title = queryTitle,
            artist = queryArtist,
        )
    }

    fun onPowerampTrack(request: PowerampLyricsRequest) {
        val queryTitle = cleanTitle(request.title).ifBlank { request.title }
        val queryArtist = request.artist?.let { cleanArtist(it).ifBlank { it } }.orEmpty()
        openAndSearch(
            trackUri = null,
            trackDurationMs = request.durationMs,
            title = queryTitle,
            artist = queryArtist,
        )
    }

    fun onSheetTitleChanged(title: String) {
        controls.update { state ->
            val sheet = state.activeSheet ?: return@update state
            state.copy(activeSheet = sheet.copy(queryTitle = title))
        }
    }

    fun onSheetArtistChanged(artist: String) {
        controls.update { state ->
            val sheet = state.activeSheet ?: return@update state
            state.copy(activeSheet = sheet.copy(queryArtist = artist))
        }
    }

    fun onRetrySheetSearch() {
        val sheet = controls.value.activeSheet ?: return
        val title = sheet.queryTitle.trim()
        if (title.isEmpty()) return
        openAndSearch(
            trackUri = sheet.trackUri,
            trackDurationMs = sheet.trackDurationMs,
            title = title,
            artist = sheet.queryArtist.trim(),
        )
    }

    fun onSelectMode(mode: LyricsMode) {
        controls.update { state ->
            val sheet = state.activeSheet ?: return@update state
            state.copy(activeSheet = sheet.copy(selectedMode = mode))
        }
    }

    fun onSelectCandidate(index: Int) {
        controls.update { state ->
            val sheet = state.activeSheet ?: return@update state
            if (index !in sheet.candidates.indices) return@update state
            val picked = sheet.candidates[index]
            val nextMode = when {
                picked.syncedLyrics != null && sheet.selectedMode == LyricsMode.SYNCED -> LyricsMode.SYNCED
                picked.plainLyrics != null && sheet.selectedMode == LyricsMode.PLAIN -> LyricsMode.PLAIN
                picked.syncedLyrics != null -> LyricsMode.SYNCED
                else -> LyricsMode.PLAIN
            }
            state.copy(
                activeSheet = sheet.copy(
                    selectedCandidateIndex = index,
                    selectedMode = nextMode,
                    embedMessage = null,
                ),
            )
        }
    }

    fun onEmbedLyrics() {
        val sheet = controls.value.activeSheet ?: return
        val uri = sheet.trackUri ?: return
        val lyrics = sheet.displayedLyrics?.takeIf { it.isNotBlank() } ?: return
        if (sheet.embedding) return

        controls.update {
            it.copy(
                activeSheet = sheet.copy(
                    embedding = true,
                    embedMessage = null,
                    needsWritePermissionUri = null,
                ),
            )
        }
        viewModelScope.launch {
            val outcome = lyricsEmbedder.embedInContentUriWithOutcome(uri, "m4a", lyrics)
            controls.update { state ->
                val current = state.activeSheet ?: return@update state
                if (current.trackUri != uri) return@update state
                when (outcome) {
                    EmbedOutcome.Success -> state.copy(
                        activeSheet = current.copy(
                            embedding = false,
                            embedMessage = "Letra incrustada en el archivo.",
                        ),
                    )
                    EmbedOutcome.NeedsWritePermission -> state.copy(
                        activeSheet = current.copy(
                            embedding = false,
                            needsWritePermissionUri = uri,
                        ),
                    )
                    is EmbedOutcome.Failed -> state.copy(
                        activeSheet = current.copy(
                            embedding = false,
                            embedMessage = outcome.reason ?: "No se pudo incrustar la letra en este archivo.",
                        ),
                    )
                }
            }
        }
    }

    fun onSaveLrcFile() {
        val sheet = controls.value.activeSheet ?: return
        val lyrics = sheet.displayedLyrics?.takeIf { it.isNotBlank() } ?: return
        val title = sheet.result?.trackName?.ifBlank { sheet.queryTitle } ?: sheet.queryTitle
        val artist = sheet.result?.artistName ?: sheet.queryArtist.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            val saved = lyricsEmbedder.saveLrcFile(title, artist, lyrics)
            controls.update { state ->
                val current = state.activeSheet ?: return@update state
                state.copy(
                    activeSheet = current.copy(
                        embedMessage = if (saved) {
                            "Archivo .lrc guardado en Download/SoundReel/Lyrics."
                        } else {
                            "No se pudo guardar el archivo .lrc."
                        },
                    ),
                )
            }
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        controls.update { state ->
            val sheet = state.activeSheet ?: return@update state
            state.copy(
                activeSheet = sheet.copy(
                    needsWritePermissionUri = null,
                    embedMessage = if (!granted) "Permiso denegado para modificar el archivo." else sheet.embedMessage,
                ),
            )
        }
        if (granted) {
            onEmbedLyrics()
        }
    }

    fun onDismissSheet() {
        searchGeneration++
        controls.update { it.copy(activeSheet = null) }
    }

    private fun openAndSearch(
        trackUri: String?,
        trackDurationMs: Long,
        title: String,
        artist: String,
    ) {
        val requestId = ++searchGeneration
        viewModelScope.launch {
            val defaultMode = settings.current().lyricsMode
            controls.update {
                it.copy(
                    activeSheet = LyricsSheetState(
                        trackUri = trackUri,
                        trackDurationMs = trackDurationMs,
                        queryTitle = title,
                        queryArtist = artist,
                        selectedMode = defaultMode,
                        loading = true,
                    ),
                )
            }
            val candidates = lyricsProvider.searchLyricsCandidates(
                title = title,
                artist = artist.takeIf { it.isNotEmpty() },
                durationMs = trackDurationMs,
            )
            val firstWithLyrics = candidates.indexOfFirst { it.pick(defaultMode) != null }
            val selectedIndex = if (firstWithLyrics >= 0) firstWithLyrics else 0
            val hasLyrics = candidates.getOrNull(selectedIndex)?.pick(defaultMode) != null
            controls.update { state ->
                if (requestId != searchGeneration) return@update state
                val current = state.activeSheet ?: return@update state
                state.copy(
                    activeSheet = current.copy(
                        candidates = candidates,
                        selectedCandidateIndex = selectedIndex,
                        loading = false,
                        searchError = if (!hasLyrics) "No se encontraron letras en LRCLIB." else null,
                    ),
                )
            }
        }
    }

    private fun refreshTracks() {
        if (controls.value.isScanning) return
        controls.update { it.copy(isScanning = true, scanFailed = false) }
        viewModelScope.launch {
            var failed = false
            try {
                repository.refresh(audio = true, video = false)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                failed = true
            }
            controls.update { it.copy(isScanning = false, scanFailed = failed) }
        }
    }

    private fun trackFolder(track: Track): String =
        track.folder?.takeIf { it.isNotBlank() } ?: UNKNOWN_FOLDER

    private fun sortTracks(tracks: List<Track>, sort: LyricsSort): List<Track> {
        val byTitle = compareBy(String.CASE_INSENSITIVE_ORDER) { track: Track -> track.title }
        val comparator = when (sort) {
            LyricsSort.RECENT -> compareByDescending<Track> { maxOf(it.dateModifiedMs, it.dateAddedMs) }.then(byTitle)
            LyricsSort.TITLE -> byTitle
            LyricsSort.ARTIST -> compareBy(String.CASE_INSENSITIVE_ORDER) { track: Track -> track.artist }.then(byTitle)
            LyricsSort.SIZE -> compareByDescending<Track> { it.sizeBytes }.then(byTitle)
        }
        return tracks.sortedWith(comparator)
    }

    private fun buildFolders(tracks: List<Track>, sort: LyricsSort): List<LyricsFolderGroup> {
        val groups = tracks.groupBy(::trackFolder).map { (path, items) ->
            LyricsFolderGroup(
                path = path,
                displayName = path.substringAfterLast('/').ifBlank { path },
                trackCount = items.size,
                totalBytes = items.sumOf { it.sizeBytes },
                latestActivityMs = items.maxOfOrNull { maxOf(it.dateModifiedMs, it.dateAddedMs) } ?: 0L,
            )
        }
        return when (sort) {
            LyricsSort.RECENT -> groups.sortedByDescending { it.latestActivityMs }
            LyricsSort.SIZE -> groups.sortedByDescending { it.totalBytes }
            LyricsSort.TITLE,
            LyricsSort.ARTIST,
            -> groups.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
        }
    }
}
