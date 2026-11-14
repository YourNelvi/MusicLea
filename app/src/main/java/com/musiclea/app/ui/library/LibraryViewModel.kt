package com.musiclea.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class LibraryUiState(
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = true,
)

class LibraryViewModel(
    repository: LibraryRepository,
) : ViewModel() {

    val uiState: StateFlow<LibraryUiState> = repository.observeTracks()
        .map { tracks -> LibraryUiState(tracks = tracks, isLoading = false) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = LibraryUiState(),
        )
}
