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

    fun setFormat(format: AudioFormat)

    fun setQuality(quality: AudioQuality)
}
