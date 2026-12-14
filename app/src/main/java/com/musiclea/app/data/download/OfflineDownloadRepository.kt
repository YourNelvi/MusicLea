package com.musiclea.app.data.download

import com.musiclea.app.data.engine.cleanArtist
import com.musiclea.app.data.engine.cleanTitle
import com.musiclea.app.data.local.DownloadDao
import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.media.CoverInspector
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.publish.PublishMetadata
import com.musiclea.app.domain.publish.deliveryFolder
import com.musiclea.app.domain.publish.deliveryName
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.DuplicateDecision
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.domain.repository.StartDownload
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs downloads against the engine and records what happened.
 *
 * The attempt is written to the database before any work starts, so the interface can show a
 * download that is already running when the app is opened again.
 */
class OfflineDownloadRepository(
    private val downloadDao: DownloadDao,
    private val engine: DownloadEngine,
    private val publisher: MediaPublisher,
    private val coverInspector: CoverInspector,
    private val settings: DownloadSettings,
    private val applicationScope: ApplicationScope,
    private val downloadRoot: DownloadRoot,
) : DownloadRepository {

    private val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    private val jobs = ConcurrentHashMap<String, Job>()

    /** The questions waiting for an answer, and the signal each attempt is held on. */
    private val decisions = MutableStateFlow<List<DuplicateDecision>>(emptyList())
    private val decisionSignals = ConcurrentHashMap<String, CompletableDeferred<DuplicateResolution>>()

    override fun observeDownloads(): Flow<List<Download>> =
        downloadDao.observeAll().map { entities -> entities.map(DownloadEntity::toDomain) }

    override fun observeProgress(): Flow<Map<String, Float>> = progress

    override suspend fun preview(url: String): ResolvedSource? {
        val target = url.trim()
        if (!isSupportedUrl(target)) return null
        return engine.resolve(target)
    }

    override suspend fun start(url: String, sourceStreamId: String?): StartDownload {
        val target = url.trim()
        if (!isSupportedUrl(target)) {
            return StartDownload.Rejected("That does not look like a link")
        }
        val running = downloadDao.countActiveForUrl(
            url = target,
            states = ACTIVE_STATES,
        )
        if (running > 0) {
            return StartDownload.Rejected("That link is already downloading")
        }

        val id = UUID.randomUUID().toString()
        downloadDao.upsert(
            DownloadEntity(
                id = id,
                sourceUrl = target,
                sourceId = null,
                title = target,
                artist = null,
                durationMs = null,
                thumbnailUrl = null,
                state = DownloadState.QUEUED,
                bytesWritten = 0,
                destinationUri = null,
                errorMessage = null,
                warning = null,
                createdAt = System.currentTimeMillis(),
            ),
        )
        val job = applicationScope.scope.launch { run(id, target, sourceStreamId) }
        jobs[id] = job
        job.invokeOnCompletion { jobs.remove(id) }
        return StartDownload.Started(id)
    }

    override fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        engine.cancel(id)
        // The coroutine may be cancelled before it ever runs, so the row is closed here as well;
        // the update is a no-op for an attempt that already finished.
        applicationScope.scope.launch {
            val changed = downloadDao.failInStates(
                id = id,
                fromStates = ACTIVE_STATES,
                state = DownloadState.FAILED,
                errorMessage = CANCELLED_MESSAGE,
            )
            if (changed > 0) progress.update { it - id }
        }
    }

    override fun observeDecisions(): Flow<List<DuplicateDecision>> = decisions

    override fun resolveDuplicate(id: String, resolution: DuplicateResolution) {
        decisionSignals.remove(id)?.complete(resolution)
    }

    override suspend fun recoverInterrupted(): Int =
        downloadDao.failAllInStates(
            fromStates = ACTIVE_STATES,
            state = DownloadState.FAILED,
            errorMessage = INTERRUPTED_MESSAGE,
        )

    private suspend fun run(id: String, url: String, sourceStreamId: String?) {
        try {
            val resolved = engine.resolve(url)
            // The choices are read when the attempt starts, so changing them later applies to
            // the next download instead of rewriting one already in flight. The stream the
            // preview pinned belongs to this attempt alone, so it rides along instead of
            // being stored.
            val options = settings.current().copy(sourceStreamId = sourceStreamId)
            if (!settleDuplicate(id, resolved, options)) return
            val queued = downloadDao.findById(id) ?: return
            downloadDao.upsert(
                queued.copy(
                    sourceId = resolved.sourceId,
                    title = resolved.title,
                    artist = resolved.artist,
                    durationMs = resolved.durationMs,
                    thumbnailUrl = resolved.thumbnailUrl,
                    state = DownloadState.RUNNING,
                ),
            )

            val directory = File(downloadRoot.directory, id)
            var keepStaging = false
            try {
                val downloaded = engine.download(url, directory, options, id) { fraction ->
                    progress.update { it + (id to fraction) }
                }

                // The cover is embedded by the engine, so the only honest check is the produced
                // file. It is inspected before publishing: the collection takes the bytes and the
                // staging copy is deleted right after.
                val coverMissing = options.embedCover && !coverInspector.hasEmbeddedCover(downloaded.file)
                val warning = if (coverMissing) NO_COVER_WARNING else null

                try {
                    // The file name is the one thing the user asked to keep untouched by default,
                    // so the readable name only replaces the source title when they opted in.
                    val publishedTitle = if (options.cleanFileName) {
                        cleanTitle(resolved.title).ifBlank { resolved.title }
                    } else {
                        resolved.title
                    }
                    val publishedArtist = resolved.artist?.let { artist ->
                        if (options.cleanFileName) cleanArtist(artist).ifBlank { artist } else artist
                    }
                    val uri = publisher.publish(
                        downloaded,
                        PublishMetadata(
                            title = publishedTitle,
                            artist = publishedArtist,
                            album = ALBUM,
                            durationMs = resolved.durationMs,
                            fileName = deliveryName(
                                pattern = options.namePattern,
                                title = publishedTitle,
                                artist = publishedArtist,
                                // A single video carries no position of its own. Playlist entries
                                // arrive with theirs, and only then is one written.
                                trackNumber = null,
                                extension = downloaded.extension,
                            ),
                            folder = deliveryFolder(
                                layout = options.folderLayout,
                                artist = publishedArtist,
                                album = ALBUM,
                                playlist = null,
                            ),
                        ),
                    )
                    // The file is already in the user's collection at this point. Recording it has
                    // to survive a cancellation that lands right here, or the collection keeps a
                    // file no attempt points at, while the list shows a cancelled download that
                    // left nothing.
                    withContext(NonCancellable) {
                        downloadDao.updateCompleted(
                            id = id,
                            state = DownloadState.COMPLETED,
                            destinationUri = uri,
                            bytesWritten = downloaded.bytes,
                            warning = warning,
                        )
                    }
                    progress.update { it + (id to 1f) }
                } catch (failure: Exception) {
                    // S7: a finished file that the collection rejected stays in app-private
                    // storage. A cancellation is not a rejected file, so it does not keep it.
                    keepStaging = failure !is CancellationException
                    throw failure
                }
            } finally {
                // The staging copy is scratch unless S7 just claimed it; leaving it behind after
                // every other outcome fills the app's own storage with a second copy of files it
                // already holds or could never use.
                if (!keepStaging) {
                    withContext(NonCancellable) { directory.deleteRecursively() }
                }
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                val changed = downloadDao.failInStates(
                    id = id,
                    fromStates = ACTIVE_STATES,
                    state = DownloadState.FAILED,
                    errorMessage = CANCELLED_MESSAGE,
                )
                if (changed > 0) progress.update { it - id }
            }
            throw cancellation
        } catch (error: Exception) {
            downloadDao.updateFailed(id, DownloadState.FAILED, error.message ?: "The download failed")
            progress.update { it + (id to 0f) }
        }
    }

    /**
     * Holds the attempt until the copy already in the collection is accounted for.
     *
     * The song is identified after the link is read, because that is the first moment the source
     * says what it is: two links that look different can point at the same song.
     *
     * @return true when the attempt may download, false when the answer stops it.
     */
    private suspend fun settleDuplicate(
        id: String,
        resolved: ResolvedSource,
        options: DownloadOptions,
    ): Boolean {
        val existing = downloadDao.completedMatching(
            sourceId = resolved.sourceId,
            title = resolved.title,
            artist = resolved.artist,
            state = DownloadState.COMPLETED,
        )
        if (existing.isEmpty()) return true

        val choice = when (options.duplicatePolicy) {
            DuplicatePolicy.ASK -> awaitDecision(id, resolved)
            DuplicatePolicy.SKIP -> DuplicateResolution.SKIP
            DuplicatePolicy.REPLACE -> DuplicateResolution.REPLACE
            DuplicatePolicy.KEEP_BOTH -> DuplicateResolution.KEEP_BOTH
        }
        return when (choice) {
            DuplicateResolution.KEEP_BOTH -> true

            DuplicateResolution.REPLACE -> {
                // The old copy goes before the new one is written, so the collection never holds
                // two files with the same name waiting to be merged by a scan.
                withContext(NonCancellable) {
                    existing.forEach { row ->
                        row.destinationUri?.let(publisher::delete)
                        downloadDao.delete(row.id)
                    }
                }
                true
            }

            DuplicateResolution.CANCEL -> {
                stopDuplicate(id, CANCELLED_MESSAGE)
                false
            }

            DuplicateResolution.SKIP -> {
                stopDuplicate(id, DUPLICATE_MESSAGE)
                false
            }
        }
    }

    /**
     * Publishes the question and waits for the answer.
     *
     * The wait belongs to the attempt's own coroutine, so cancelling the download releases it
     * without a second message: the cancellation path already closes the row.
     */
    private suspend fun awaitDecision(id: String, resolved: ResolvedSource): DuplicateResolution {
        val signal = CompletableDeferred<DuplicateResolution>()
        decisionSignals[id] = signal
        decisions.update { it + DuplicateDecision(id = id, title = resolved.title) }
        try {
            return signal.await()
        } finally {
            decisionSignals.remove(id)
            decisions.update { current -> current.filterNot { it.id == id } }
        }
    }

    private suspend fun stopDuplicate(id: String, message: String) {
        withContext(NonCancellable) {
            downloadDao.updateFailed(id, DownloadState.FAILED, message)
        }
        progress.update { it - id }
    }
}

/**
 * Whether a string looks like something the engine can fetch.
 *
 * The engine decides what it can read, but a link that is not one is rejected before any work
 * is scheduled.
 */
internal fun isSupportedUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

private fun DownloadEntity.toDomain(): Download = Download(
    id = id,
    sourceUrl = sourceUrl,
    sourceId = sourceId,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    state = state,
    bytesWritten = bytesWritten,
    destinationUri = destinationUri,
    errorMessage = errorMessage,
    warning = warning,
    createdAt = createdAt,
)

private const val ALBUM = "MusicLea"
private const val NO_COVER_WARNING = "Saved without the cover art"
private val ACTIVE_STATES = listOf(DownloadState.QUEUED, DownloadState.RUNNING)
private const val CANCELLED_MESSAGE = "Cancelled"
private const val DUPLICATE_MESSAGE = "That song is already in your collection"
private const val INTERRUPTED_MESSAGE = "The app closed before the download finished"
