package com.musiclea.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * What the shell needs to know for itself.
 *
 * The bottom bar is drawn outside every screen, so the count of work in flight cannot come from
 * one of them. It comes from the same repository they all read, which keeps the badge honest even
 * when the user is not looking at the list.
 */
class AppViewModel(repository: DownloadRepository) : ViewModel() {

    val activeDownloads: StateFlow<Int> = repository.observeDownloads()
        .map { downloads ->
            downloads.count { download -> download.state in ACTIVE_STATES }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = 0,
        )
}

/** The states an attempt can still move on from, so it is work in flight. */
private val ACTIVE_STATES = listOf(
    DownloadState.QUEUED,
    DownloadState.INSPECTING,
    DownloadState.DOWNLOADING,
    DownloadState.POST_PROCESSING,
)
