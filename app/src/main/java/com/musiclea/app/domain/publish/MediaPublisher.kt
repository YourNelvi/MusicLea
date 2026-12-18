package com.musiclea.app.domain.publish

import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.OutputType

/**
 * The port that hands a finished download to the shared music collection.
 */
interface MediaPublisher {

    /**
     * Publishes [file] and returns where it landed.
     *
     * @throws MediaPublishException when the music collection refuses the file.
     */
    fun publish(file: DownloadedFile, metadata: PublishMetadata): String

    /**
     * Removes a file that a previous attempt published.
     *
     * Only the collection knows where a file landed, so replacing a download starts here instead
     * of from the path the publish reported.
     */
    fun delete(uri: String)
}

/**
 * What the shared collection should know about a published file.
 *
 * @property title display title of the file.
 * @property artist performer, when known.
 * @property album album the file belongs to, when known.
 * @property durationMs length of the media, when known.
 * @property fileName the name the file gets in the collection.
 * @property folder the folder, under the shared collection, the file rests in.
 * @property trackNumber position of the song in its album or playlist, when known.
 * @property outputType which kind of media this is. It decides the collection the file lands in:
 *   a video never goes to the music one.
 */
data class PublishMetadata(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val fileName: String,
    val folder: String,
    val trackNumber: Int? = null,
    val outputType: OutputType = OutputType.AUDIO,
)
