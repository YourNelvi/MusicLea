package com.musiclea.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryPermissionState {
    Unknown,
    Granted,
    Denied,
}

data class LibraryUiState(
    val permission: LibraryPermissionState = LibraryPermissionState.Unknown,
    val tracks: List<Track> = emptyList(),
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val scanFailed: Boolean = false,
) {
    /** The library was read successfully and the device reported nothing. */
    val isEmpty: Boolean
        get() = hasScanned && !isScanning && !scanFailed && tracks.isEmpty()
}

class LibraryViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val permission = MutableStateFlow(LibraryPermissionState.Unknown)
    private val scanning = MutableStateFlow(false)
    private val hasScanned = MutableStateFlow(false)
    private val scanFailed = MutableStateFlow(false)

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeTracks(),
        permission,
        scanning,
        hasScanned,
        scanFailed,
    ) { tracks, permission, scanning, hasScanned, scanFailed ->
        LibraryUiState(
            permission = permission,
            tracks = tracks,
            isScanning = scanning,
            hasScanned = hasScanned,
            scanFailed = scanFailed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = LibraryUiState(),
    )

    /**
     * Reports the permission the screen observed. A scan starts only on the transition into
     * granted, so repeated resume callbacks never trigger repeated scans.
     */
    fun onPermissionChanged(granted: Boolean) {
        val wasGranted = permission.value == LibraryPermissionState.Granted
        permission.value = if (granted) {
            LibraryPermissionState.Granted
        } else {
            LibraryPermissionState.Denied
        }
        if (granted && !wasGranted) {
            refresh()
        }
    }

    fun refresh() {
        if (scanning.value) return
        viewModelScope.launch {
            scanning.value = true
            scanFailed.value = false
            try {
                repository.refresh()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                scanFailed.value = true
            } finally {
                scanning.value = false
                hasScanned.value = true
            }
        }
    }
}
