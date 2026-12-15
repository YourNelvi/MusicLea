package com.musiclea.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Which attempts the queue shows.
 *
 * The queue holds songs and videos, and they are different things: one lands in the music
 * collection and the other in the movies one. The filter lets the user look at one at a time
 * without losing the other.
 */
enum class DownloadFilter(val label: String) {
    ALL(label = "All"),
    AUDIO(label = "Audio"),
    VIDEO(label = "Video"),
}

data class DownloadsUiState(
    val downloads: List<Download> = emptyList(),
    val progress: Map<String, Float> = emptyMap(),
    /** Which medium the queue is showing. */
    val filter: DownloadFilter = DownloadFilter.ALL,
) {
    /** The attempts the filter leaves on screen. */
    val visibleDownloads: List<Download>
        get() = when (filter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.AUDIO -> downloads.filter { it.outputType == OutputType.AUDIO }
            DownloadFilter.VIDEO -> downloads.filter { it.outputType == OutputType.VIDEO }
        }
}

class DownloadsViewModel(
    private val repository: DownloadRepository,
) : ViewModel() {

    private val filter = MutableStateFlow(DownloadFilter.ALL)

    val uiState: StateFlow<DownloadsUiState> = combine(
        repository.observeDownloads(),
        repository.observeProgress(),
        filter,
    ) { downloads, progress, filter ->
        DownloadsUiState(downloads = downloads, progress = progress, filter = filter)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = DownloadsUiState(),
    )

    /** Stops the attempt running under [id] and marks it cancelled. */
    fun cancel(id: String) {
        repository.cancel(id)
    }

    /** Shows only the attempts of one medium, or all of them. */
    fun onFilterChange(filter: DownloadFilter) {
        this.filter.value = filter
    }
}
