package com.musiclea.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.data.engine.cleanArtist
import com.musiclea.app.data.engine.cleanTitle
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.domain.repository.LibraryRepository
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryPermissionState {
    Unknown,
    Granted,
    Denied,
}

/**
 * Which collection the library is showing.
 *
 * The device keeps songs and videos in two different collections and the app reads them with
 * two different permissions; the library shows them as two sections for the same reason.
 */
enum class LibraryMedium(val label: String) {
    AUDIO(label = "Audio"),
    VIDEO(label = "Video"),
}

data class LibraryUiState(
    /** The audio read permission. */
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    /** The video read permission. */
    val videoPermission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val medium: LibraryMedium = LibraryMedium.AUDIO,
    val tracks: List<Track> = emptyList(),
    val videos: List<Video> = emptyList(),
    /** What the user typed to find a row; blank shows every row. */
    val query: String = "",
    /** The order the rows are shown in. */
    val sort: LibrarySort = LibrarySort.NAME,
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    /** The audio collection could not be read in the last scan. */
    val audioScanFailed: Boolean = false,
    /** The video collection could not be read in the last scan. */
    val videoScanFailed: Boolean = false,
) {
    /** The audio library was read successfully and the device reported nothing. */
    val audioEmpty: Boolean
        get() = hasScanned && !isScanning && !audioScanFailed && tracks.isEmpty()

    /** The video library was read successfully with its permission and the device reported nothing. */
    val videoEmpty: Boolean
        get() = hasScanned && !isScanning && !videoScanFailed && videos.isEmpty() &&
            videoPermission == LibraryPermissionState.Granted

    /** The audio rows left by the query, in the chosen order. */
    val visibleTracks: List<Track>
        get() = arrangeTracks(tracks, query, sort)

    /** The video rows left by the query, in the chosen order. */
    val visibleVideos: List<Video>
        get() = arrangeVideos(videos, query, sort)

    /** The library has music, but the query hides all of it. */
    val audioNoMatches: Boolean
        get() = tracks.isNotEmpty() && query.isNotBlank() && visibleTracks.isEmpty()

    /** The library has videos, but the query hides all of them. */
    val videoNoMatches: Boolean
        get() = videos.isNotEmpty() && query.isNotBlank() && visibleVideos.isEmpty()
}

data class LibraryLyricsState(
    val title: String,
    val artist: String?,
    val uri: String,
    val loading: Boolean = true,
    val lyrics: String? = null,
    val error: String? = null,
    val embedding: Boolean = false,
    val embedMessage: String? = null,
)

class LibraryViewModel(
    private val repository: LibraryRepository,
    private val lyricsProvider: LyricsProvider? = null,
    private val lyricsEmbedder: LyricsEmbedder? = null,
    private val settings: DownloadSettings? = null,
) : ViewModel() {

    private val _lyricsDialog = MutableStateFlow<LibraryLyricsState?>(null)
    val lyricsDialog: StateFlow<LibraryLyricsState?> = _lyricsDialog.asStateFlow()

    private data class Controls(
        val audioPermission: LibraryPermissionState = LibraryPermissionState.Unknown,
        val videoPermission: LibraryPermissionState = LibraryPermissionState.Unknown,
        val medium: LibraryMedium = LibraryMedium.AUDIO,
        val query: String = "",
        val sort: LibrarySort = LibrarySort.NAME,
        val isScanning: Boolean = false,
        val hasScanned: Boolean = false,
        val audioScanFailed: Boolean = false,
        val videoScanFailed: Boolean = false,
    )

    private val controls = MutableStateFlow(Controls())

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeTracks(),
        repository.observeVideos(),
        controls,
    ) { tracks, videos, current ->
        LibraryUiState(
            permission = current.audioPermission,
            videoPermission = current.videoPermission,
            medium = current.medium,
            tracks = tracks,
            videos = videos,
            query = current.query,
            sort = current.sort,
            isScanning = current.isScanning,
            hasScanned = current.hasScanned,
            audioScanFailed = current.audioScanFailed,
            videoScanFailed = current.videoScanFailed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = LibraryUiState(),
    )

    /**
     * Reports the permissions the screen observed. A scan starts only on a transition into
     * granted, so repeated resume callbacks never trigger repeated scans.
     */
    fun onPermissionsChanged(audioGranted: Boolean, videoGranted: Boolean) {
        val previous = controls.value
        controls.update {
            it.copy(
                audioPermission = if (audioGranted) {
                    LibraryPermissionState.Granted
                } else {
                    LibraryPermissionState.Denied
                },
                videoPermission = if (videoGranted) {
                    LibraryPermissionState.Granted
                } else {
                    LibraryPermissionState.Denied
                },
            )
        }
        val newlyGranted =
            (audioGranted && previous.audioPermission != LibraryPermissionState.Granted) ||
                (videoGranted && previous.videoPermission != LibraryPermissionState.Granted)
        if (newlyGranted) refresh()
    }

    /** Shows the other collection. The one left behind keeps its rows. */
    fun onMediumChange(medium: LibraryMedium) {
        controls.update { it.copy(medium = medium) }
    }

    /** Narrows both sections to the rows that mention [query]. */
    fun onQueryChange(query: String) {
        controls.update { it.copy(query = query) }
    }

    /** Orders both sections by the chosen field. */
    fun onSortChange(sort: LibrarySort) {
        controls.update { it.copy(sort = sort) }
    }

    /**
     * Forgets an item after the device confirmed its file was deleted.
     *
     * The system dialog owns the file itself; the row leaves the library as soon as the device
     * says yes, and the next scan cannot bring it back because the file is gone.
     */
    fun onDeleted(medium: LibraryMedium, id: Long) {
        viewModelScope.launch {
            when (medium) {
                LibraryMedium.AUDIO -> repository.removeTrack(id)
                LibraryMedium.VIDEO -> repository.removeVideo(id)
            }
        }
    }

    /**
     * Reads both collections again, one after the other.
     *
     * The two collections are read separately so a failure only belongs to the section that failed:
     * a device that cannot list the videos still leaves the music library readable. Each collection
     * is replaced only by a complete scan of itself, so a failed read never wipes what the app
     * already knows.
     */
    fun refresh() {
        if (controls.value.isScanning) return
        viewModelScope.launch {
            controls.update {
                it.copy(isScanning = true, audioScanFailed = false, videoScanFailed = false)
            }
            val granted = controls.value
            var audioFailed = false
            var videoFailed = false
            if (granted.audioPermission == LibraryPermissionState.Granted) {
                try {
                    repository.refresh(audio = true, video = false)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    audioFailed = true
                }
            }
            if (granted.videoPermission == LibraryPermissionState.Granted) {
                try {
                    repository.refresh(audio = false, video = true)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    videoFailed = true
                }
            }
            controls.update {
                it.copy(
                    audioScanFailed = audioFailed,
                    videoScanFailed = videoFailed,
                    isScanning = false,
                    hasScanned = true,
                )
            }
        }
    }

    fun onLookupLyrics(title: String, subtitle: String, durationMs: Long, uri: String) {
        val rawArtist = subtitle.substringBefore(" · ").trim().takeIf { it.isNotEmpty() }
        val queryTitle = cleanTitle(title).ifBlank { title }
        val queryArtist = rawArtist?.let { cleanArtist(it).ifBlank { it } }
        _lyricsDialog.value = LibraryLyricsState(
            title = queryTitle,
            artist = queryArtist,
            uri = uri,
            loading = true,
        )
        viewModelScope.launch {
            val mode = settings?.current()?.lyricsMode ?: LyricsMode.SYNCED
            val result = lyricsProvider?.fetchLyrics(queryTitle, queryArtist, durationMs)
            val lyricsText = result?.pick(mode)
            _lyricsDialog.update { current ->
                if (current?.uri != uri) return@update current
                current.copy(
                    loading = false,
                    lyrics = lyricsText,
                    error = if (lyricsText == null) "No se encontraron letras en LRCLIB." else null,
                )
            }
        }
    }

    fun onEmbedLyrics() {
        val current = _lyricsDialog.value ?: return
        val lyrics = current.lyrics?.takeIf { it.isNotBlank() } ?: return
        if (current.embedding) return
        _lyricsDialog.value = current.copy(embedding = true, embedMessage = null)
        viewModelScope.launch {
            val ok = lyricsEmbedder?.embedInContentUri(current.uri, "m4a", lyrics) == true
            _lyricsDialog.update { latest ->
                if (latest?.uri != current.uri) return@update latest
                latest.copy(
                    embedding = false,
                    embedMessage = if (ok) {
                        "Letra incrustada en el archivo."
                    } else {
                        "No se pudo incrustar la letra en este archivo."
                    },
                )
            }
        }
    }

    fun onDismissLyrics() {
        _lyricsDialog.value = null
    }
}
