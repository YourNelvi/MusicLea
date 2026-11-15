package com.musiclea.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val engineVersion: String? = null,
    val isUpdating: Boolean = false,
    val message: String? = null,
    val downloadOptions: DownloadOptions = DownloadOptions(),
)

class SettingsViewModel(
    private val engine: DownloadEngine,
    private val settings: DownloadSettings,
) : ViewModel() {

    private val version = MutableStateFlow(engine.version())
    private val updating = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> =
        combine(version, updating, message, settings.options) { version, updating, message, options ->
            SettingsUiState(
                engineVersion = version,
                isUpdating = updating,
                message = message,
                downloadOptions = options,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = SettingsUiState(
                engineVersion = version.value,
                downloadOptions = settings.current(),
            ),
        )

    fun onFormatChange(format: AudioFormat) {
        settings.setFormat(format)
    }

    fun onQualityChange(quality: AudioQuality) {
        settings.setQuality(quality)
    }

    /**
     * Asks the engine to update itself.
     *
     * The update reaches out to the internet, so it can fail for reasons that have nothing to do
     * with the app. The reason is shown instead of a silent failure.
     */
    fun onUpdateEngine() {
        // The flag is raised before the coroutine starts, so a second tap while the update is
        // still queued cannot start a second one.
        if (updating.value) return
        updating.value = true
        message.value = null
        viewModelScope.launch {
            message.value = when (val result = engine.update()) {
                EngineUpdate.Updated -> {
                    version.value = engine.version()
                    "The download engine was updated"
                }

                EngineUpdate.AlreadyCurrent -> "The download engine is already up to date"
                is EngineUpdate.Failed -> result.reason
            }
            updating.value = false
        }
    }
}
