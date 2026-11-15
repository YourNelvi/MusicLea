package com.musiclea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val url: String = "",
    val current: Download? = null,
    val progress: Float = 0f,
    val rejection: String? = null,
)

class HomeViewModel(
    private val repository: DownloadRepository,
) : ViewModel() {

    private val url = MutableStateFlow("")
    private val rejection = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        url,
        rejection,
        repository.observeDownloads(),
        repository.observeProgress(),
    ) { url, rejection, downloads, progress ->
        val current = downloads.firstOrNull()
        HomeUiState(
            url = url,
            current = current,
            progress = current?.let { progress[it.id] } ?: 0f,
            rejection = rejection,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = HomeUiState(),
    )

    fun onUrlChange(value: String) {
        url.value = value
        rejection.value = null
    }

    fun onDownload() {
        val target = url.value.trim()
        if (target.isEmpty()) {
            rejection.value = "Paste a link first"
            return
        }
        viewModelScope.launch {
            when (val result = repository.start(target)) {
                is StartDownload.Started -> rejection.value = null
                is StartDownload.Rejected -> rejection.value = result.reason
            }
        }
    }
}
