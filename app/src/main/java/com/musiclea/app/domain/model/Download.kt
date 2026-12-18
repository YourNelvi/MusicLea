package com.musiclea.app.domain.model

import com.musiclea.app.domain.engine.OutputType

/**
 * One download attempt, from the URL the user pasted to the file it produced.
 *
 * @property id stable identifier of the attempt.
 * @property sourceUrl the URL the user asked for.
 * @property sourceId identifier the engine reported for that URL, when it could resolve one.
 * @property title display title, empty until the source is resolved.
 * @property artist uploader reported by the source, when available.
 * @property durationMs length of the source, when known.
 * @property thumbnailUrl cover art of the source, when available.
 * @property state where the attempt currently stands.
 * @property bytesWritten bytes downloaded so far.
 * @property destinationUri location of the published file, once the attempt completed.
 * @property errorMessage why the attempt failed, when it did.
 * @property warning what the app could not verify about a finished file, when something is
 *   missing from it. A finished download with a warning is still in the collection.
 * @property outputType which kind of media this attempt produces. It decides the collection the
 *   file lands in and the section of the queue the attempt belongs to.
 * @property qualityLabel how the file was produced, as a short label (`M4A · 128 kbps`,
 *   `720p · MP4`). It is stored with the attempt, because the settings may change once the file
 *   is saved and a finished download has to keep saying how it was made.
 * @property createdAt wall clock time the attempt was created, in epoch milliseconds.
 */
data class Download(
    val id: String,
    val sourceUrl: String,
    val sourceId: String?,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
    val state: DownloadState,
    val bytesWritten: Long,
    val destinationUri: String?,
    val errorMessage: String?,
    val warning: String? = null,
    val outputType: OutputType = OutputType.AUDIO,
    val qualityLabel: String? = null,
    val createdAt: Long,
)
