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
import com.musiclea.app.ui.library.LibraryPermissionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LyricsSheetState(
    val trackUri: String? = null,
    val trackDurationMs: Long = 0L,
    val queryTitle: String = "",
    val queryArtist: String = "",
    val result: LyricsResult? = null,
    val selectedMode: LyricsMode = LyricsMode.SYNCED,
    val loading: Boolean = false,
    val searchError: String? = null,
    val embedding: Boolean = false,
    val embedMessage: String? = null,
    val needsWritePermissionUri: String? = null,
) {
    val displayedLyrics: String?
        get() = result?.pick(selectedMode)
}

data class LyricsUiState(
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val tracks: List<Track> = emptyList(),
    val visibleTracks: List<Track> = emptyList(),
    val filterQuery: String = "",
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
    val manualTitle: String = "",
    val manualArtist: String = "",
    val activeSheet: LyricsSheetState? = null,
)

private data class LyricsControlState(
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val filterQuery: String = "",
    val isScanning: Boolean = false,
    val scanFailed: Boolean = false,
    val manualTitle: String = "",
    val manualArtist: String = "",
    val activeSheet: LyricsSheetState? = null,
)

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
    ) { tracks, state ->
        val query = state.filterQuery.trim()
        val visible = if (query.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    (track.album?.contains(query, ignoreCase = true) == true)
            }
        }
        LyricsUiState(
            permission = state.permission,
            tracks = tracks,
            visibleTracks = visible,
            filterQuery = state.filterQuery,
            isScanning = state.isScanning,
            scanFailed = state.scanFailed,
            manualTitle = state.manualTitle,
            manualArtist = state.manualArtist,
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
                    EmbedOutcome.Failed -> state.copy(
                        activeSheet = current.copy(
                            embedding = false,
                            embedMessage = "No se pudo incrustar la letra en este archivo.",
                        ),
                    )
                }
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
            val result = lyricsProvider.fetchLyrics(
                title = title,
                artist = artist.takeIf { it.isNotEmpty() },
                durationMs = trackDurationMs,
            )
            val hasLyrics = result?.pick(defaultMode) != null
            controls.update { state ->
                if (requestId != searchGeneration) return@update state
                val current = state.activeSheet ?: return@update state
                state.copy(
                    activeSheet = current.copy(
                        result = result,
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
}
