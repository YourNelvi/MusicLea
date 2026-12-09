package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A repository that answers without a database, so a screen can be driven from a test.
 */
class FakeDownloadRepository : DownloadRepository {

    private val downloads = MutableStateFlow<List<Download>>(emptyList())
    private val progress = MutableStateFlow<Map<String, Float>>(emptyMap())

    /** What [preview] answers for a link, or null when the link is not one. */
    var source: ResolvedSource? = ResolvedSource(
        sourceId = "source-1",
        title = "Song",
        artist = "Artist",
        durationMs = 222_000L,
        thumbnailUrl = null,
    )

    var previewError: Exception? = null

    /** Blocks [preview] until it is released, so a read in flight can be observed. */
    var previewGate: CompletableDeferred<Unit>? = null

    var previewCount: Int = 0
        private set

    var startResult: StartDownload = StartDownload.Started("download-1")

    override fun observeDownloads(): Flow<List<Download>> = downloads

    override fun observeProgress(): Flow<Map<String, Float>> = progress

    override suspend fun preview(url: String): ResolvedSource? {
        previewCount++
        previewGate?.await()
        previewError?.let { throw it }
        return url.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { source }
    }

    override suspend fun start(url: String): StartDownload = startResult

    override fun cancel(id: String) = Unit

    override suspend fun recoverInterrupted(): Int = 0
}
