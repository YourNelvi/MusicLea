package com.musiclea.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.BandwidthLimit
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResultNotifications
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the download choices in the app's own preferences.
 *
 * The values are a few words and flags, so a preference file is enough; a database would be a
 * heavier solution for the same result. Every choice is written in one `update`, so the stored
 * file and the in-memory state never disagree about what the user selected.
 */
class SharedPreferencesDownloadSettings(
    context: Context,
) : DownloadSettings {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())

    override val options: Flow<DownloadOptions> = state.asStateFlow()

    override fun current(): DownloadOptions = state.value

    override fun update(transform: (DownloadOptions) -> DownloadOptions) {
        val next = transform(state.value)
        preferences.edit {
            putString(FORMAT_KEY, next.format.name)
            putString(QUALITY_KEY, next.quality.name)
            putBoolean(ASK_QUALITY_KEY, next.askQualityOnPaste)
            putBoolean(EMBED_COVER_KEY, next.embedCover)
            putBoolean(CROP_COVER_KEY, next.cropCover)
            putBoolean(EMBED_LYRICS_KEY, next.embedLyrics)
            putBoolean(SAVE_LRC_FILE_KEY, next.saveLrcFile)
            putString(LYRICS_MODE_KEY, next.lyricsMode.name)
            putBoolean(CLEAN_JUNK_TAGS_KEY, next.cleanJunkTags)
            putBoolean(CLEAN_TITLE_KEY, next.cleanTitle)
            putBoolean(CLEAN_FILE_NAME_KEY, next.cleanFileName)
            putString(DUPLICATE_POLICY_KEY, next.duplicatePolicy.name)
            putString(FOLDER_LAYOUT_KEY, next.folderLayout.name)
            putString(NAME_PATTERN_KEY, next.namePattern.name)
            putString(AUDIO_FOLDER_KEY, next.audioFolder)
            putString(VIDEO_FOLDER_KEY, next.videoFolder)
            putString(RESOLUTION_CAP_KEY, next.resolutionCap.name)
            putBoolean(DOWNLOAD_SUBTITLES_KEY, next.downloadSubtitles)
            putString(MAX_CONCURRENT_KEY, next.maxConcurrentDownloads.name)
            putString(BANDWIDTH_LIMIT_KEY, next.bandwidthLimit.name)
            putBoolean(WIFI_ONLY_KEY, next.wifiOnly)
            putBoolean(CHARGING_ONLY_KEY, next.chargingOnly)
            putBoolean(RESUME_INTERRUPTED_KEY, next.resumeInterrupted)
            putString(RESULT_NOTIFICATIONS_KEY, next.resultNotifications.name)
        }
        state.value = read()
    }

    /** Reads the stored choices, falling back to what this app considers the best default. */
    private fun read(): DownloadOptions {
        val fallback = DownloadOptions()
        return DownloadOptions(
            format = format(),
            quality = quality(),
            askQualityOnPaste = preferences.getBoolean(ASK_QUALITY_KEY, fallback.askQualityOnPaste),
            embedCover = preferences.getBoolean(EMBED_COVER_KEY, fallback.embedCover),
            cropCover = preferences.getBoolean(CROP_COVER_KEY, fallback.cropCover),
            embedLyrics = preferences.getBoolean(EMBED_LYRICS_KEY, fallback.embedLyrics),
            saveLrcFile = preferences.getBoolean(SAVE_LRC_FILE_KEY, fallback.saveLrcFile),
            lyricsMode = enumOrDefault(preferences.getString(LYRICS_MODE_KEY, null), fallback.lyricsMode),
            cleanJunkTags = preferences.getBoolean(CLEAN_JUNK_TAGS_KEY, fallback.cleanJunkTags),
            cleanTitle = preferences.getBoolean(CLEAN_TITLE_KEY, fallback.cleanTitle),
            cleanFileName = preferences.getBoolean(CLEAN_FILE_NAME_KEY, fallback.cleanFileName),
            duplicatePolicy = duplicatePolicy(),
            folderLayout = folderLayout(),
            namePattern = namePattern(),
            audioFolder = preferences.getString(AUDIO_FOLDER_KEY, fallback.audioFolder)
                ?.takeIf { it.isNotBlank() } ?: fallback.audioFolder,
            videoFolder = preferences.getString(VIDEO_FOLDER_KEY, fallback.videoFolder)
                ?.takeIf { it.isNotBlank() } ?: fallback.videoFolder,
            resolutionCap = resolutionCap(),
            downloadSubtitles = preferences.getBoolean(
                DOWNLOAD_SUBTITLES_KEY,
                fallback.downloadSubtitles,
            ),
            maxConcurrentDownloads = maxConcurrentDownloads(),
            bandwidthLimit = enumOrDefault(
                preferences.getString(BANDWIDTH_LIMIT_KEY, null),
                fallback.bandwidthLimit,
            ),
            wifiOnly = preferences.getBoolean(WIFI_ONLY_KEY, fallback.wifiOnly),
            chargingOnly = preferences.getBoolean(CHARGING_ONLY_KEY, fallback.chargingOnly),
            resumeInterrupted = preferences.getBoolean(
                RESUME_INTERRUPTED_KEY,
                fallback.resumeInterrupted,
            ),
            resultNotifications = enumOrDefault<ResultNotifications>(
                preferences.getString(RESULT_NOTIFICATIONS_KEY, null),
                fallback.resultNotifications,
            ),
        )
    }

    /**
     * A stored format that no longer exists migrates to the default.
     *
     * The app used to offer MP3 and FLAC; both were conversions of a lossy source, so a stored
     * value for either one becomes Opus instead of silently keeping a format the picker no longer
     * shows.
     */
    private fun format(): AudioFormat {
        val stored = preferences.getString(FORMAT_KEY, null)
        return when (stored) {
            "MP3", "FLAC" -> AudioFormat.OPUS
            null -> AudioFormat.OPUS
            else -> AudioFormat.entries.firstOrNull { it.name == stored } ?: AudioFormat.OPUS
        }
    }

    /**
     * The old profiles migrate by meaning, not by name: Best was the source ceiling, High capped
     * at 160 and Medium at 96.
     */
    private fun quality(): AudioQuality {
        val stored = preferences.getString(QUALITY_KEY, null)
        return when (stored) {
            "BEST" -> AudioQuality.AUTO
            "HIGH" -> AudioQuality.Q160
            "MEDIUM" -> AudioQuality.Q96
            null -> AudioQuality.AUTO
            else -> AudioQuality.entries.firstOrNull { it.name == stored } ?: AudioQuality.AUTO
        }
    }

    private fun duplicatePolicy(): DuplicatePolicy =
        enumOrDefault(preferences.getString(DUPLICATE_POLICY_KEY, null), DuplicatePolicy.ASK)

    private fun folderLayout(): FolderLayout =
        enumOrDefault(preferences.getString(FOLDER_LAYOUT_KEY, null), FolderLayout.FLAT)

    private fun namePattern(): NamePattern =
        enumOrDefault(preferences.getString(NAME_PATTERN_KEY, null), NamePattern.TITLE_ARTIST)

    /**
     * The resolution ceiling a stored value no longer names.
     *
     * The cap is a limit, so a value that is not one of the ceilings the app offers falls back
     * to the highest one rather than to no limit at all.
     */
    private fun resolutionCap(): ResolutionCap =
        enumOrDefault(preferences.getString(RESOLUTION_CAP_KEY, null), ResolutionCap.P1080)

    /**
     * How many downloads run at the same time.
     *
     * A stored value that names no limit the app offers falls back to four: a phone can carry
     * that many, and an unknown value is never a reason to let the app run wide open.
     */
    private fun maxConcurrentDownloads(): MaxConcurrentDownloads =
        enumOrDefault(preferences.getString(MAX_CONCURRENT_KEY, null), MaxConcurrentDownloads.FOUR)

    private inline fun <reified T : Enum<T>> enumOrDefault(stored: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == stored } ?: fallback

    private companion object {
        const val FILE_NAME = "download-settings"
        const val FORMAT_KEY = "format"
        const val QUALITY_KEY = "quality"
        const val ASK_QUALITY_KEY = "ask_quality_on_paste"
        const val EMBED_COVER_KEY = "embed_cover"
        const val CROP_COVER_KEY = "crop_cover"
        const val EMBED_LYRICS_KEY = "embed_lyrics"
        const val SAVE_LRC_FILE_KEY = "save_lrc_file"
        const val LYRICS_MODE_KEY = "lyrics_mode"
        const val CLEAN_JUNK_TAGS_KEY = "clean_junk_tags"
        const val CLEAN_TITLE_KEY = "clean_title"
        const val CLEAN_FILE_NAME_KEY = "clean_file_name"
        const val DUPLICATE_POLICY_KEY = "duplicate_policy"
        const val FOLDER_LAYOUT_KEY = "folder_layout"
        const val NAME_PATTERN_KEY = "name_pattern"
        const val AUDIO_FOLDER_KEY = "audio_folder"
        const val VIDEO_FOLDER_KEY = "video_folder"
        const val RESOLUTION_CAP_KEY = "resolution_cap"
        const val DOWNLOAD_SUBTITLES_KEY = "download_subtitles"
        const val MAX_CONCURRENT_KEY = "max_concurrent_downloads"
        const val BANDWIDTH_LIMIT_KEY = "bandwidth_limit"
        const val WIFI_ONLY_KEY = "wifi_only"
        const val CHARGING_ONLY_KEY = "charging_only"
        const val RESUME_INTERRUPTED_KEY = "resume_interrupted"
        const val RESULT_NOTIFICATIONS_KEY = "result_notifications"
    }
}
