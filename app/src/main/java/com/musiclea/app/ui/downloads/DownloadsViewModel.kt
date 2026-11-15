package com.musiclea.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DownloadsUiState(
    val downloads: List<Download> = emptyList(),
)

class DownloadsViewModel(
    private val repository: DownloadRepository,
) : ViewModel() {

    val uiState: StateFlow<DownloadsUiState> = repository.observeDownloads()
        .map { downloads -> DownloadsUiState(downloads = downloads) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = DownloadsUiState(),
        )
}
