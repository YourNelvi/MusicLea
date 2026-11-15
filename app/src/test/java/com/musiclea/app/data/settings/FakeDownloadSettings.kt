package com.musiclea.app.data.settings

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The download choices, held in memory instead of in preferences. */
class FakeDownloadSettings(
    initial: DownloadOptions = DownloadOptions(),
) : DownloadSettings {

    private val state = MutableStateFlow(initial)

    override val options: Flow<DownloadOptions> = state.asStateFlow()

    override fun current(): DownloadOptions = state.value

    override fun setFormat(format: AudioFormat) {
        state.value = state.value.copy(format = format)
    }

    override fun setQuality(quality: AudioQuality) {
        state.value = state.value.copy(quality = quality)
    }
}
