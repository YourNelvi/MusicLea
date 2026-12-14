package com.musiclea.app.data.publish

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.publish.MediaPublishException
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.publish.PublishMetadata

/**
 * Publishes finished downloads into the shared music collection.
 *
 * The collection is what every other music app on the device reads, so a file that lands there
 * is reachable by the player's own library, without MusicLea keeping the bytes.
 */
class MediaStorePublisher(
    context: Context,
) : MediaPublisher {

    private val resolver = context.applicationContext.contentResolver

    override fun publish(file: DownloadedFile, metadata: PublishMetadata): String {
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

        try {
            resolver.openOutputStream(uri)?.use { output ->
                file.file.inputStream().use { input -> input.copyTo(output) }
            } ?: throw MediaPublishException("The file could not be written to the music collection")
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw if (error is MediaPublishException) {
                error
            } else {
                MediaPublishException("The file could not be written to the music collection", error)
            }
        }

        val published = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
        resolver.update(uri, published, null, null)

        // The shared copy exists now, so the private one is no longer needed.
        file.file.delete()

        return uri.toString()
    }

    override fun delete(uri: String) {
        // A row the collection already lost is not an error: replacing a download must not fail
        // because someone removed the old file from their player first.
        runCatching { resolver.delete(Uri.parse(uri), null, null) }
    }
}

/**
 * The media type of a downloaded file, from its extension.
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
