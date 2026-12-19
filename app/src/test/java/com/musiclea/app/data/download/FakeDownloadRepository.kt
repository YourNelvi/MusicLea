package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.DuplicateDecision
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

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

    /**
     * Sources for successive [preview] calls, consumed in order.
     *
     * Two links answered at once must be told apart, or a stale answer looks like a fresh one.
     */
    val previewSources = ArrayDeque<ResolvedSource?>()

    var previewError: Exception? = null

    /** Blocks [preview] until it is released, so a read in flight can be observed. */
    var previewGate: CompletableDeferred<Unit>? = null

    /**
     * Gates for [preview] calls that ignore cancellation, like the engine's blocking read.
     *
     * The real engine answers from a blocking call, so a cancelled read keeps working until it
     * returns; only then does the coroutine observe the cancellation.
     */
    val blockingPreviewGates = ArrayDeque<CompletableDeferred<Unit>>()

    var previewCount: Int = 0
        private set

    var startResult: StartDownload = StartDownload.Started("download-1")

    var requestedUrl: String? = null

    /** The stream the last [start] pinned, so a test can check what the screen asked for. */
    var requestedStreamId: String? = null

    /** The medium the last [start] asked for, so a test can check what the screen asked for. */
    var requestedOutputType: OutputType? = null

    /** The video quality the last [start] pinned, so a test can check what the screen asked for. */
    var requestedVideoQuality: VideoQuality? = null

    /** The subtitle language the last [start] pinned, so a test can check what the screen asked for. */
    var requestedSubtitleLanguage: String? = null

    /** The playlist entries the last [start] selected, or null when the whole list was requested. */
    var requestedPlaylistEntryIds: Set<String>? = null

    /** What [listSubtitles] answers, or empty when the source has no subtitles. */
    var subtitles: List<SubtitleTrack> = emptyList()

    /** When set, [listSubtitles] fails with this, so the screen's answer can be observed. */
    var subtitlesError: Exception? = null

    var subtitleCount: Int = 0
        private set

    private val decisions = MutableStateFlow<List<DuplicateDecision>>(emptyList())

    /** The answers given to duplicate questions, in order. */
    val resolvedDuplicates = mutableListOf<Pair<String, DuplicateResolution>>()

    override fun observeDownloads(): Flow<List<Download>> = downloads

    /** Publishes the downloads a screen will observe. */
    fun publish(downloads: List<Download>) {
        this.downloads.value = downloads
    }

    override fun observeProgress(): Flow<Map<String, Float>> = progress

    /** When set, [preview] answers with this playlist instead of the single song. */
    var playlist: ResolvedPlaylist? = null

    override suspend fun preview(url: String): ResolvedLink? {
        previewCount++
        previewGate?.await()
        blockingPreviewGates.removeFirstOrNull()?.let { gate ->
            withContext(NonCancellable) { gate.await() }
        }
        previewError?.let { throw it }
        val answered = if (previewSources.isEmpty()) source else previewSources.removeFirst()
        return url.takeIf { it.startsWith("https://", ignoreCase = true) }?.let {
            playlist?.let(ResolvedLink::Playlist) ?: answered?.let(ResolvedLink::Track)
        }
    }

    override suspend fun listSubtitles(url: String): List<SubtitleTrack> {
        subtitleCount++
        subtitlesError?.let { throw it }
        return subtitles
    }

    override suspend fun start(
        url: String,
        sourceStreamId: String?,
        outputType: OutputType,
        videoQuality: VideoQuality?,
        subtitleLanguage: String?,
        selectedPlaylistEntryIds: Set<String>?,
        knownSource: ResolvedSource?,
    ): StartDownload {
        requestedUrl = url
        requestedStreamId = sourceStreamId
        requestedOutputType = outputType
        requestedVideoQuality = videoQuality
        requestedSubtitleLanguage = subtitleLanguage
        requestedPlaylistEntryIds = selectedPlaylistEntryIds
        return startResult
    }

    override fun observeDecisions(): Flow<List<DuplicateDecision>> = decisions

    override fun resolveDuplicate(id: String, resolution: DuplicateResolution) {
        resolvedDuplicates += id to resolution
        decisions.value = decisions.value.filterNot { it.id == id }
    }

    /** Publishes a question, as a download held on a duplicate would. */
    fun askAbout(id: String, title: String) {
        decisions.value = decisions.value + DuplicateDecision(id = id, title = title)
    }

    override fun cancel(id: String) = Unit

    override suspend fun retry(id: String): StartDownload = startResult

    override suspend fun delete(id: String) {
        downloads.value = downloads.value.filterNot { it.id == id }
    }

    override suspend fun clearFinished() {
        downloads.value = downloads.value.filter { it.state in com.musiclea.app.domain.model.IN_FLIGHT_STATES }
    }

    override suspend fun recoverInterrupted(): Int = 0
}
