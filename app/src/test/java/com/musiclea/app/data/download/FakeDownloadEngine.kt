package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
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
    var engineVersion: String? = null
    var updateResult: EngineUpdate? = null
    var updateCount: Int = 0

    /** The choices the last download was asked for, so a test can prove they travelled. */
    var requestedOptions: DownloadOptions? = null

    /** Blocks the update until it is released, so a running update can be observed. */
    var updateGate: CompletableDeferred<Unit>? = null

    /** Blocks the download until it is released, so a cancellation can land mid-write. */
    var downloadGate: CompletableDeferred<Unit>? = null

    private val progressSteps = mutableListOf<Float>()

    override suspend fun resolve(url: String): ResolvedSource {
        resolveError?.let { throw it }
        gate?.await()
        return resolved
    }

    override suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile {
        // The real engine writes the staging file as it goes, so a failure still leaves one
        // behind; the fake does the same so the cleanup can be observed.
        destination.mkdirs()
        downloadGate?.await()
        downloadError?.let {
            File(destination, "file.m4a.part").writeText("partial")
            throw it
        }
        requestedOptions = options
        progressSteps.forEach(onProgress)
        val file = File(destination, "file.m4a").apply { writeText("audio") }
        return DownloadedFile(file, "m4a", file.length())
    }

    override fun cancel(processId: String): Boolean {
        cancelledProcess = processId
        return true
    }

    override fun version(): String? = engineVersion

    override suspend fun update(): EngineUpdate {
        updateCount++
        updateGate?.await()
        updateResult?.let { return it }
        return EngineUpdate.AlreadyCurrent
    }

    /** Makes the engine report progress, in order. */
    fun reportsProgress(vararg steps: Float) {
        progressSteps.clear()
        progressSteps.addAll(steps.asList())
    }
}
