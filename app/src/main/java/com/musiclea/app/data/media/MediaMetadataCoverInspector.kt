package com.musiclea.app.data.media

import android.media.MediaMetadataRetriever
import com.musiclea.app.domain.media.CoverInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Asks the platform's media reader whether a file has a picture in it.
 *
 * A file the reader cannot open is reported as having no cover: the app only produces containers
 * the platform indexes, so a reader that refuses the file already means the collection will not
 * find a cover in it either.
 */
class MediaMetadataCoverInspector : CoverInspector {

    override suspend fun hasEmbeddedCover(file: File): Boolean = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture?.isNotEmpty() == true
        } catch (error: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    override suspend fun videoHeight(file: File): Int? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
            if (width != null && height != null && width > 0 && height > 0) {
                minOf(width, height)
            } else {
                height?.takeIf { it > 0 }
            }
        } catch (error: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    override suspend fun audioBitrateKbps(file: File): Int? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
            if (bitrateBps != null) {
                return@withContext (bitrateBps / 1_000L).toInt().takeIf { it > 0 }
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?: return@withContext null
            val bytes = file.length().takeIf { it > 0L } ?: return@withContext null
            ((bytes * 8L) / durationMs).toInt().takeIf { it > 0 }
        } catch (error: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
