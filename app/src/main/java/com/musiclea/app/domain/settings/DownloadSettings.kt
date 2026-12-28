package com.musiclea.app.domain.settings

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
import kotlinx.coroutines.flow.Flow

/** The download choices the user made, kept across launches. */
interface DownloadSettings {
    val options: Flow<DownloadOptions>

    /** The choices in force right now, for work that is about to start. */
    fun current(): DownloadOptions

    /** Replaces the whole set of choices in one write. */
    fun update(transform: (DownloadOptions) -> DownloadOptions)

    fun setAudioFolder(folder: String) {
        update { it.copy(audioFolder = folder) }
    }

    fun setVideoFolder(folder: String) {
        update { it.copy(videoFolder = folder) }
    }

    fun setBandwidthLimit(limit: BandwidthLimit) {
        update { it.copy(bandwidthLimit = limit) }
    }

    fun setSaveLrcFile(enabled: Boolean) {
        update { it.copy(saveLrcFile = enabled) }
    }

    fun setFormat(format: AudioFormat) {
        update { it.copy(format = format) }
    }

    fun setQuality(quality: AudioQuality) {
        update { it.copy(quality = quality) }
    }

    /** Whether the app asks which stream to use once the link is read. */
    fun setAskQualityOnPaste(ask: Boolean) {
        update { it.copy(askQualityOnPaste = ask) }
    }

    /** Whether the cover travels inside the file. */
    fun setEmbedCover(embed: Boolean) {
        update { it.copy(embedCover = embed) }
    }

    /** Whether the cover is cropped to a square before it is embedded. */
    fun setCropCover(crop: Boolean) {
        update { it.copy(cropCover = crop) }
    }

    /** Whether the tags the source adds for its own catalog are removed. */
    fun setCleanJunkTags(clean: Boolean) {
        update { it.copy(cleanJunkTags = clean) }
    }

    /** Whether the title tag is cleaned. */
    fun setCleanTitle(clean: Boolean) {
        update { it.copy(cleanTitle = clean) }
    }

    /** Whether the published file name is cleaned too. */
    fun setCleanFileName(clean: Boolean) {
        update { it.copy(cleanFileName = clean) }
    }

    /** What happens when the song is already in the collection. */
    fun setDuplicatePolicy(policy: DuplicatePolicy) {
        update { it.copy(duplicatePolicy = policy) }
    }

    /** Where the published file is placed under the collection. */
    fun setFolderLayout(layout: FolderLayout) {
        update { it.copy(folderLayout = layout) }
    }

    /** How the published file is named. */
    fun setNamePattern(pattern: NamePattern) {
        update { it.copy(namePattern = pattern) }
    }

    /** The resolution a video download never goes over. */
    fun setResolutionCap(cap: ResolutionCap) {
        update { it.copy(resolutionCap = cap) }
    }

    /** How many downloads may run at the same time. */
    fun setMaxConcurrentDownloads(value: MaxConcurrentDownloads) {
        update { it.copy(maxConcurrentDownloads = value) }
    }

    /** Whether downloads are restricted to Wi-Fi / unmetered networks. */
    fun setWifiOnly(enabled: Boolean) {
        update { it.copy(wifiOnly = enabled) }
    }

    /** Whether downloads only start while the phone is charging. */
    fun setChargingOnly(enabled: Boolean) {
        update { it.copy(chargingOnly = enabled) }
    }

    /** Whether interrupted downloads are picked up again when the app opens. */
    fun setResumeInterrupted(enabled: Boolean) {
        update { it.copy(resumeInterrupted = enabled) }
    }

    /** How finished downloads are announced. */
    fun setResultNotifications(mode: ResultNotifications) {
        update { it.copy(resultNotifications = mode) }
    }

    /** Whether the video section offers the subtitles a link has and embeds the one picked. */
    fun setDownloadSubtitles(enabled: Boolean) {
        update { it.copy(downloadSubtitles = enabled) }
    }

    /** Whether downloaded songs fetch and embed lyrics automatically. */
    fun setEmbedLyrics(enabled: Boolean) {
        update { it.copy(embedLyrics = enabled) }
    }

    /** Preferred format when fetching or embedding lyrics. */
    fun setLyricsMode(mode: LyricsMode) {
        update { it.copy(lyricsMode = mode) }
    }
}
