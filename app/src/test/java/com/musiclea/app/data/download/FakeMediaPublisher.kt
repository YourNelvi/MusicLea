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

    override fun publish(file: DownloadedFile, metadata: PublishMetadata): String {
        error?.let { throw it }
        publishedFile = file
        publishedMetadata = metadata
        return "content://media/external/audio/media/1"
    }
}
