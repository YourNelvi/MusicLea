package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.publish.PublishMetadata

/**
 * A publisher that records what it was given instead of writing to the music collection.
 */
class FakeMediaPublisher : MediaPublisher {

    var publishedFile: DownloadedFile? = null
    var publishedMetadata: PublishMetadata? = null
    var error: Exception? = null

    /** The collection entries [delete] was asked to remove, in order. */
    val deletedUris = mutableListOf<String>()

    override fun publish(file: DownloadedFile, metadata: PublishMetadata): String {
        error?.let { throw it }
        publishedFile = file
        publishedMetadata = metadata
        return "content://media/external/audio/media/1"
    }

    override fun delete(uri: String) {
        deletedUris += uri
    }
}
