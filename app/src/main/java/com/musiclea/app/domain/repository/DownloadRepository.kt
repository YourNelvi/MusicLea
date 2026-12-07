package com.musiclea.app.domain.repository

import com.musiclea.app.domain.model.Download
import kotlinx.coroutines.flow.Flow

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

    /**
     * Starts a download.
     *
     * @return [StartDownload.Started] when the attempt was accepted, [StartDownload.Rejected]
     *   with the reason when it was not.
     */
    suspend fun start(url: String): StartDownload

    /** Stops the attempt running under [id]. */
    fun cancel(id: String)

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
}

/** The outcome of asking for a download. */
sealed interface StartDownload {
    data class Started(val id: String) : StartDownload
    data class Rejected(val reason: String) : StartDownload
}
