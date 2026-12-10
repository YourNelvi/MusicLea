package com.musiclea.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the download choices in the app's own preferences.
 *
 * The values are a few words, so a preference file is enough; a database would be a heavier
 * solution for the same result.
 */
class SharedPreferencesDownloadSettings(
    context: Context,
) : DownloadSettings {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())

    override val options: Flow<DownloadOptions> = state.asStateFlow()

    override fun current(): DownloadOptions = state.value

    override fun setFormat(format: AudioFormat) {
        preferences.edit { putString(FORMAT_KEY, format.name) }
        state.value = read()
    }

    override fun setQuality(quality: AudioQuality) {
        preferences.edit { putString(QUALITY_KEY, quality.name) }
        state.value = read()
    }

    /** Reads the stored choices, falling back to what this app considers the best default. */
    private fun read(): DownloadOptions {
        val fallback = DownloadOptions()
        val format = preferences.getString(FORMAT_KEY, null)
            ?.let { name -> AudioFormat.entries.firstOrNull { it.name == name } }
            ?: fallback.format
        val quality = preferences.getString(QUALITY_KEY, null)
            ?.let { name -> AudioQuality.entries.firstOrNull { it.name == name } }
            ?: fallback.quality
        return DownloadOptions(format = format, quality = quality)
    }

    private companion object {
        const val FILE_NAME = "download-settings"
        const val FORMAT_KEY = "format"
        const val QUALITY_KEY = "quality"
    }
}
