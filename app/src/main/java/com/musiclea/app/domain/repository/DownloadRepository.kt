package com.musiclea.app.domain.repository

import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.model.Download
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * The port that owns the life of a download.
 */
interface DownloadRepository {

    /** Every attempt ever made, newest first. */
    fun observeDownloads(): Flow<List<Download>>

    /**
     * Live progress of the attempts that are running, as a fraction between 0 and 1.
     *
     * Progress is not persisted: it only means something while the download is running.
     */
    fun observeProgress(): Flow<Map<String, Float>>

    /** Live speed and ETA labels for active attempts, keyed by download id. */
    fun observeTransferStats(): Flow<Map<String, String>> = flowOf(emptyMap())

    /**
     * Reads what [url] points at, without downloading anything and without writing a row.
     *
     * The same answer a download would use for its title and cover, asked ahead of time. A caller
     * that only wants to show the track must not create a download to find it out. A link that
     * names a playlist answers with the whole list, so the screen can say how many songs it holds.
     *
     * @return what the link points at, or null when it is not a link this app can ask about.
     * @throws com.musiclea.app.domain.engine.DownloadEngineException when the source cannot be read.
     */
    suspend fun preview(url: String): ResolvedLink?

    /**
     * Lists the subtitle languages the source offers for [url], without downloading anything.
     *
     * @return the languages the source reported, or an empty list when it is not a link this app
     *   can ask about or the source has none.
     * @throws com.musiclea.app.domain.engine.DownloadEngineException when the source cannot be read.
     */
    suspend fun listSubtitles(url: String): List<SubtitleTrack>

    /**
     * Starts a download.
     *
     * @param sourceStreamId the source stream the user pinned in the preview, or null to let the
     *   engine choose the best one the format accepts.
     * @param outputType which kind of media the download produces. It decides the engine
     *   arguments, the collection the file lands in and the section of the queue it shows in.
     * @param videoQuality the video quality the user pinned in the preview, or null to let the
     *   engine choose the best one under the ceiling.
     * @param subtitleLanguage the subtitle language the user picked for a video download, or
     *   null for no subtitles.
     * @return [StartDownload.Started] when the attempt was accepted, [StartDownload.Rejected]
     *   with the reason when it was not.
     */
    suspend fun start(
        url: String,
        sourceStreamId: String? = null,
        outputType: OutputType = OutputType.AUDIO,
        videoQuality: VideoQuality? = null,
        subtitleLanguage: String? = null,
        selectedPlaylistEntryIds: Set<String>? = null,
        knownSource: ResolvedSource? = null,
    ): StartDownload

    /** Stops the attempt running under [id]. */
    fun cancel(id: String)

    /** Retries a failed or canceled attempt under [id]. */
    suspend fun retry(id: String): StartDownload

    /** Removes a finished, failed or canceled attempt from the queue history. */
    suspend fun delete(id: String)

    /** Removes all completed, failed and canceled entries from the queue history. */
    suspend fun clearFinished()

    /**
     * The attempts waiting for an answer about a duplicate, newest last.
     *
     * An attempt appears here only while the download is held before its first byte, and only
     * when the configured policy is to ask.
     */
    fun observeDecisions(): Flow<List<DuplicateDecision>>

    /** Answers the question held for [id], which lets the attempt continue or stops it. */
    fun resolveDuplicate(id: String, resolution: DuplicateResolution)

    /**
     * Marks the attempts a previous process left queued or running as failed.
     *
     * A download cannot survive the process that owns it, so any row still active when the app
     * starts again belongs to an attempt that is gone. Marking it failed also releases the
     * one-at-a-time guard on its link.
     *
     * @return how many rows were recovered.
     */
    suspend fun recoverInterrupted(): Int

    /**
     * Starts again the downloads [recoverInterrupted] just closed, when the user allows it.
     *
     * Only downloads whose song was already known are picked up: a link that was still being read
     * has nothing to continue from. Their working folders are kept, so the engine carries on from
     * the partial file instead of starting at zero.
     *
     * @return how many downloads were started again.
     */
    suspend fun resumeInterrupted(): Int = 0

    /** Cancels every download that is running or waiting. */
    fun cancelAll() = Unit

    /** Gives the same answer to every duplicate question that is waiting. */
    fun resolveAllDuplicates(resolution: DuplicateResolution) = Unit

    /** Deletes the working folders nobody came back for. @return how many were deleted. */
    suspend fun purgeAbandonedStaging(): Int = 0

    /** The bytes held by working folders that no running download needs. */
    suspend fun temporaryStorageBytes(): Long = 0L

    /** Deletes those working folders. @return the bytes freed. */
    suspend fun clearTemporaryStorage(): Long = 0L
}

/** The outcome of asking for a download. */
sealed interface StartDownload {
    data class Started(val id: String) : StartDownload
    data class Rejected(val reason: String) : StartDownload
}
