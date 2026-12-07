package com.musiclea.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DownloadsUiState(
    val downloads: List<Download> = emptyList(),
    val progress: Map<String, Float> = emptyMap(),
)

class DownloadsViewModel(
    private val repository: DownloadRepository,
) : ViewModel() {

    val uiState: StateFlow<DownloadsUiState> = combine(
        repository.observeDownloads(),
        repository.observeProgress(),
    ) { downloads, progress ->
        DownloadsUiState(downloads = downloads, progress = progress)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = DownloadsUiState(),
    )

    /** Stops the attempt running under [id] and marks it cancelled. */
    fun cancel(id: String) {
        repository.cancel(id)
    }
}
