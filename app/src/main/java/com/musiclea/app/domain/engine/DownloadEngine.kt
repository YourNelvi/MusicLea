package com.musiclea.app.domain.engine

import java.io.File

/**
 * The port MusicLea uses to fetch audio, independent of what actually does the fetching.
 *
 * The implementation behind this port is the one that decides which sources work, so the rest
 * of the app never talks to it directly.
 */
interface DownloadEngine {

    /**
     * Reads what a URL points at, without downloading anything.
     *
     * A link that names a playlist answers with the whole list, because the caller has to decide
     * whether it wants every entry before a process is started.
     *
     * @throws DownloadEngineException when the source cannot be read.
     */
    suspend fun resolve(url: String): ResolvedLink

    /**
     * Lists the subtitle languages the source offers for [url], without downloading anything.
     *
     * The preview does not carry them because asking for them is a second read of the source:
     * the screen only pays for it when the user asks which subtitles a video has.
     *
     * @return the languages the source reported, manual before automatic, or an empty list when
     *   the source has none.
     * @throws DownloadEngineException when the source cannot be read.
     */
    suspend fun listSubtitles(url: String): List<SubtitleTrack>

    /**
     * Downloads one audio file into [destination], which must be an empty directory reserved for
     * this attempt.
     *
     * @param options the container and quality the finished file must have.
     * @param processId identifies this attempt, so it can be cancelled through [cancel].
     * @param onProgress reports the download progress as a fraction between 0 and 1.
     * @throws DownloadEngineException when the download fails.
     */
    suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile

    suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
        onTransferStats: (String?) -> Unit,
    ): DownloadedFile = download(url, destination, options, processId, onProgress)

    /** Stops the attempt running under [processId]. Returns whether a process was stopped. */
    fun cancel(processId: String): Boolean

    /**
     * The version of the engine in use, or null when the bundled one is still in place.
     */
    fun version(): String?

    /**
     * Updates the engine to the latest stable release of the downloader it wraps.
     *
     * @throws DownloadEngineException when the update cannot be attempted.
     */
    suspend fun update(): EngineUpdate

    /** Lists the entries behind [url] (playlist, feed, search page) without downloading. */
    suspend fun listEntries(url: String, maxEntries: Int? = null): ResolvedPlaylist =
        throw DownloadEngineException("Esta fuente no puede listar entradas")
}
