package com.musiclea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.StartDownload
import com.musiclea.app.domain.settings.DownloadSettings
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
    val options: DownloadOptions = DownloadOptions(),
)

class HomeViewModel(
    private val repository: DownloadRepository,
    private val settings: DownloadSettings,
) : ViewModel() {

    private val url = MutableStateFlow("")
    private val rejection = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        url,
        rejection,
        repository.observeDownloads(),
        repository.observeProgress(),
        settings.options,
    ) { url, rejection, downloads, progress, options ->
        val current = downloads.firstOrNull()
        HomeUiState(
            url = url,
            current = current,
            progress = current?.let { progress[it.id] } ?: 0f,
            rejection = rejection,
            options = options,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = HomeUiState(options = settings.current()),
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

    fun onFormatChange(format: AudioFormat) {
        settings.setFormat(format)
    }

    fun onQualityChange(quality: AudioQuality) {
        settings.setQuality(quality)
    }

    /** Stops the download the screen is following, if there is one. */
    fun onCancel() {
        uiState.value.current?.let { repository.cancel(it.id) }
    }
}
