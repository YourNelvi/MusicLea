package com.musiclea.app.data.publish

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.publish.MediaPublishException
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.publish.PublishMetadata

/**
 * Publishes finished downloads into the shared collection.
 *
 * The collection is what every other music app on the device reads, so a file that lands there
 * is reachable by the player's own library, without MusicLea keeping the bytes. A video goes to
 * the movies collection instead: the two collections are read by different apps, and a video in
 * the music one shows up with no picture anywhere.
 */
class MediaStorePublisher(
    context: Context,
) : MediaPublisher {

    private val resolver = context.applicationContext.contentResolver

    override fun publish(file: DownloadedFile, metadata: PublishMetadata): String =
        when (metadata.outputType) {
            OutputType.AUDIO -> publishAudio(file, metadata)
            OutputType.VIDEO -> publishVideo(file, metadata)
        }

    /** Writes the file into the music collection, where every player looks for it. */
    private fun publishAudio(file: DownloadedFile, metadata: PublishMetadata): String {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, metadata.fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeTypeOf(file.extension))
            put(MediaStore.Audio.Media.RELATIVE_PATH, metadata.folder)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.TITLE, metadata.title)
            metadata.artist?.let {
                put(MediaStore.Audio.Media.ARTIST, it)
                put(MediaStore.Audio.Media.ALBUM_ARTIST, it)
            }
            metadata.album?.let { put(MediaStore.Audio.Media.ALBUM, it) }
            metadata.durationMs?.let { put(MediaStore.Audio.Media.DURATION, it) }
            metadata.trackNumber?.let { put(MediaStore.Audio.Media.TRACK, it) }
            // The row stays invisible until the bytes are in place, so no player can read a
            // half written file.
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw MediaPublishException("The music collection refused the file")

        writeInto(uri, file, MUSIC_COLLECTION)

        val published = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
        resolver.update(uri, published, null, null)

        // The shared copy exists now, so the private one is no longer needed.
        file.file.delete()

        return uri.toString()
    }

    /**
     * Writes the file into the movies collection.
     *
     * The video collection has no music flag and no track number: the columns belong to the
     * audio side of the provider, and a row that claims to be a song is a row the music apps
     * will show without a picture.
     */
    private fun publishVideo(file: DownloadedFile, metadata: PublishMetadata): String {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, metadata.fileName)
            put(MediaStore.Video.Media.MIME_TYPE, videoMimeTypeOf(file.extension))
            put(MediaStore.Video.Media.RELATIVE_PATH, metadata.folder)
            put(MediaStore.Video.Media.TITLE, metadata.title)
            metadata.artist?.let { put(MediaStore.Video.Media.ARTIST, it) }
            metadata.album?.let { put(MediaStore.Video.Media.ALBUM, it) }
            metadata.durationMs?.let { put(MediaStore.Video.Media.DURATION, it) }
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw MediaPublishException("The video collection refused the file")

        writeInto(uri, file, VIDEO_COLLECTION)

        val published = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        resolver.update(uri, published, null, null)

        file.file.delete()

        return uri.toString()
    }

    /**
     * Copies the finished file into the row the provider just opened.
     *
     * A row that cannot be written to is removed again: a half written file that stays in the
     * collection is worse than no file at all, because the provider would show it as playable.
     */
    private fun writeInto(uri: Uri, file: DownloadedFile, collection: String) {
        try {
            resolver.openOutputStream(uri)?.use { output ->
                file.file.inputStream().use { input -> input.copyTo(output) }
            } ?: throw MediaPublishException("The file could not be written to the $collection collection")
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw if (error is MediaPublishException) {
                error
            } else {
                MediaPublishException("The file could not be written to the $collection collection", error)
            }
        }
    }

    override fun delete(uri: String) {
        // A row the collection already lost is not an error: replacing a download must not fail
        // because someone removed the old file from their player first.
        runCatching { resolver.delete(Uri.parse(uri), null, null) }
    }
}

/** The name of the music collection, as the messages about it say it. */
private const val MUSIC_COLLECTION = "music"

/** The name of the video collection, as the messages about it say it. */
private const val VIDEO_COLLECTION = "video"

/**
 * The media type of a downloaded audio file, from its extension.
 */
internal fun mimeTypeOf(extension: String): String = when (extension.lowercase()) {
    "m4a", "mp4", "m4b" -> "audio/mp4"
    "mp3" -> "audio/mpeg"
    "webm" -> "audio/webm"
    "opus" -> "audio/opus"
    "ogg", "oga" -> "audio/ogg"
    "flac" -> "audio/flac"
    "wav" -> "audio/wav"
    else -> "audio/*"
}

/**
 * The media type of a downloaded video file, from its extension.
 *
 * The container decides how the file is played, so the type has to be the real one: a video
 * declared as audio is a file no gallery app opens.
 */
internal fun videoMimeTypeOf(extension: String): String = when (extension.lowercase()) {
    "mp4", "m4v" -> "video/mp4"
    "webm" -> "video/webm"
    "mkv" -> "video/x-matroska"
    "mov" -> "video/quicktime"
    "avi" -> "video/x-msvideo"
    else -> "video/*"
}
