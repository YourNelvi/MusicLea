package com.musiclea.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val scanFailed: Boolean = false,
) {
    /** The audio library was read successfully and the device reported nothing. */
    val audioEmpty: Boolean
        get() = hasScanned && !isScanning && !scanFailed && tracks.isEmpty()

    /** The video library was read successfully with its permission and the device reported nothing. */
    val videoEmpty: Boolean
        get() = hasScanned && !isScanning && !scanFailed && videos.isEmpty() &&
            videoPermission == LibraryPermissionState.Granted
}

class LibraryViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {

    private data class Controls(
        val audioPermission: LibraryPermissionState = LibraryPermissionState.Unknown,
        val videoPermission: LibraryPermissionState = LibraryPermissionState.Unknown,
        val medium: LibraryMedium = LibraryMedium.AUDIO,
        val isScanning: Boolean = false,
        val hasScanned: Boolean = false,
        val scanFailed: Boolean = false,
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
            isScanning = current.isScanning,
            hasScanned = current.hasScanned,
            scanFailed = current.scanFailed,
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

    fun refresh() {
        if (controls.value.isScanning) return
        viewModelScope.launch {
            controls.update { it.copy(isScanning = true, scanFailed = false) }
            val granted = controls.value
            try {
                repository.refresh(
                    audio = granted.audioPermission == LibraryPermissionState.Granted,
                    video = granted.videoPermission == LibraryPermissionState.Granted,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                controls.update { it.copy(scanFailed = true) }
            } finally {
                controls.update { it.copy(isScanning = false, hasScanned = true) }
            }
        }
    }
}
