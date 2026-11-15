package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.ResolvedSource
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/**
 * An engine that writes a file instead of calling yt-dlp.
 */
class FakeDownloadEngine(
    private val resolved: ResolvedSource = ResolvedSource(
        sourceId = "source-1",
        title = "Song",
        artist = "Artist",
        durationMs = 1_000L,
        thumbnailUrl = null,
    ),
) : DownloadEngine {

    /** Blocks [resolve] until it is released, so a running attempt can be observed. */
    var gate: CompletableDeferred<Unit>? = null

    var resolveError: Exception? = null
    var downloadError: Exception? = null
    var cancelledProcess: String? = null

    private val progressSteps = mutableListOf<Float>()

    override suspend fun resolve(url: String): ResolvedSource {
        resolveError?.let { throw it }
        gate?.await()
        return resolved
    }

    override suspend fun download(
        url: String,
        destination: File,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile {
        downloadError?.let { throw it }
        progressSteps.forEach(onProgress)
        destination.mkdirs()
        val file = File(destination, "file.m4a").apply { writeText("audio") }
        return DownloadedFile(file, "m4a", file.length())
    }

    override fun cancel(processId: String): Boolean {
        cancelledProcess = processId
        return true
    }

    /** Makes the engine report progress, in order. */
    fun reportsProgress(vararg steps: Float) {
        progressSteps.clear()
        progressSteps.addAll(steps.asList())
    }
}
