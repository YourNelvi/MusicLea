package com.musiclea.app.domain.settings

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import kotlinx.coroutines.flow.Flow

/** The download choices the user made, kept across launches. */
interface DownloadSettings {
    val options: Flow<DownloadOptions>

    /** The choices in force right now, for work that is about to start. */
    fun current(): DownloadOptions

    /** Replaces the whole set of choices in one write. */
    fun update(transform: (DownloadOptions) -> DownloadOptions)

    fun setFormat(format: AudioFormat) {
        update { it.copy(format = format) }
    }

    fun setQuality(quality: AudioQuality) {
        update { it.copy(quality = quality) }
    }
}
