package com.musiclea.app.data.download

import com.musiclea.app.data.engine.cleanArtist
import com.musiclea.app.data.engine.cleanTitle
import com.musiclea.app.data.local.DownloadDao
import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.engine.detectedAudioQualityLabel
import com.musiclea.app.domain.engine.detectedVideoQualityLabel
import com.musiclea.app.domain.engine.downloadQualityLabel
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.media.CoverInspector
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.model.IN_FLIGHT_STATES
import com.musiclea.app.domain.network.NetworkPolicy
import com.musiclea.app.domain.power.PowerPolicy
import com.musiclea.app.domain.publish.MediaPublisher
import com.musiclea.app.domain.publish.PublishMetadata
import com.musiclea.app.domain.publish.deliveryFolder
import com.musiclea.app.domain.publish.deliveryName
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.DownloadServiceController
import com.musiclea.app.domain.repository.DuplicateDecision
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.domain.repository.StartDownload
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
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
    private val lyricsProvider: LyricsProvider? = null,
    private val lyricsEmbedder: LyricsEmbedder? = null,
    private val networkPolicy: NetworkPolicy = NetworkPolicy { true },
    private val serviceController: DownloadServiceController = DownloadServiceController.Noop,
    private val powerPolicy: PowerPolicy = PowerPolicy { true },
    private val clock: () -> Long = System::currentTimeMillis,
) : DownloadRepository {

    private val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    private val transferStats = MutableStateFlow<Map<String, String>>(emptyMap())
    private val jobs = ConcurrentHashMap<String, Job>()

    /** The downloads the last process left half way, waiting for [resumeInterrupted]. */
    @Volatile
    private var interruptedToResume: List<DownloadEntity> = emptyList()

    /** The questions waiting for an answer, and the signal each attempt is held on. */
    private val decisions = MutableStateFlow<List<DuplicateDecision>>(emptyList())
    private val decisionSignals = ConcurrentHashMap<String, CompletableDeferred<DuplicateResolution>>()

    /**
     * The slots the downloads may use at the same time.
     *
     * The limit is read from the settings every time a slot is taken, so raising or lowering it
     * applies to the downloads that are still waiting.
     */
    private val gate = DownloadGate { settings.current().maxConcurrentDownloads.limit }

    init {
        // A limit that grows has to wake the downloads that are waiting for a slot, or they would
        // stay queued until the next one finishes on its own.
        applicationScope.scope.launch {
            settings.options
                .map { it.maxConcurrentDownloads.limit }
                .distinctUntilChanged()
                .collect { gate.wake() }
        }
    }

    override fun observeDownloads(): Flow<List<Download>> =
        downloadDao.observeAll().map { entities -> entities.map(DownloadEntity::toDomain) }

    override fun observeProgress(): Flow<Map<String, Float>> = progress

    override fun observeTransferStats(): Flow<Map<String, String>> = transferStats

    override suspend fun preview(url: String): ResolvedLink? {
        val target = url.trim()
        if (!isSupportedUrl(target)) return null
        return engine.resolve(target)
    }

    override suspend fun listSubtitles(url: String): List<SubtitleTrack> {
        val target = url.trim()
        if (!isSupportedUrl(target)) return emptyList()
        return engine.listSubtitles(target)
    }

    override suspend fun start(
        url: String,
        sourceStreamId: String?,
        outputType: OutputType,
        videoQuality: VideoQuality?,
        subtitleLanguage: String?,
        selectedPlaylistEntryIds: Set<String>?,
        knownSource: ResolvedSource?,
    ): StartDownload = startInternal(
        url = url,
        sourceStreamId = sourceStreamId,
        outputType = outputType,
        videoQuality = videoQuality,
        subtitleLanguage = subtitleLanguage,
        selectedPlaylistEntryIds = selectedPlaylistEntryIds,
        knownSource = knownSource,
        playlistTitle = null,
        trackNumber = null,
    )

    /**
     * Starts a download, optionally remembering the playlist it belongs to.
     *
     * The playlist is only known to a retry or a resume: a link pasted by the user is resolved
     * after the row exists, and a playlist link replaces its row by one per entry.
     */
    private suspend fun startInternal(
        url: String,
        sourceStreamId: String? = null,
        outputType: OutputType,
        videoQuality: VideoQuality? = null,
        subtitleLanguage: String? = null,
        selectedPlaylistEntryIds: Set<String>? = null,
        knownSource: ResolvedSource? = null,
        playlistTitle: String?,
        trackNumber: Int?,
    ): StartDownload {
        val target = url.trim()
        if (!isSupportedUrl(target)) {
            return StartDownload.Rejected("El enlace no parece válido")
        }
        if (settings.current().wifiOnly && !networkPolicy.isUnmeteredConnected()) {
            return StartDownload.Rejected("Conéctate a Wi-Fi para descargar (modo Solo Wi-Fi activado)")
        }
        if (settings.current().chargingOnly && !powerPolicy.isCharging()) {
            return StartDownload.Rejected("Conecta el cargador para descargar (modo Solo cargando activado)")
        }
        val running = downloadDao.countActiveForUrl(
            url = target,
            states = IN_FLIGHT_STATES,
        )
        if (running > 0) {
            return StartDownload.Rejected("Ese enlace ya se está descargando")
        }

        val id = UUID.randomUUID().toString()
        downloadDao.upsert(
            DownloadEntity(
                id = id,
                sourceUrl = target,
                sourceId = knownSource?.sourceId,
                title = knownSource?.title ?: target,
                artist = knownSource?.artist,
                durationMs = knownSource?.durationMs,
                thumbnailUrl = knownSource?.thumbnailUrl,
                state = DownloadState.QUEUED,
                bytesWritten = 0,
                destinationUri = null,
                errorMessage = null,
                warning = null,
                outputType = outputType,
                // The quality is decided now, so the row says how the file will be made even
                // before the link is read.
                qualityLabel = downloadQualityLabel(
                    settings.current().copy(outputType = outputType, videoQuality = videoQuality),
                ),
                createdAt = System.currentTimeMillis(),
                playlistTitle = playlistTitle,
                trackNumber = trackNumber,
            ),
        )
        val job = applicationScope.scope.launch {
            run(
                id = id,
                url = target,
                sourceStreamId = sourceStreamId,
                outputType = outputType,
                videoQuality = videoQuality,
                subtitleLanguage = subtitleLanguage,
                selectedPlaylistEntryIds = selectedPlaylistEntryIds,
                knownSource = knownSource,
                playlistTitle = playlistTitle,
                trackNumber = trackNumber,
            )
        }
        jobs[id] = job
        job.invokeOnCompletion {
            jobs.remove(id)
            syncForegroundService()
        }
        syncForegroundService()
        return StartDownload.Started(id)
    }

    override suspend fun retry(id: String): StartDownload {
        val existing = downloadDao.findById(id)
            ?: return StartDownload.Rejected("No se encontró la descarga")
        if (existing.state in IN_FLIGHT_STATES) {
            return StartDownload.Rejected("La descarga ya está en curso")
        }
        if (settings.current().wifiOnly && !networkPolicy.isUnmeteredConnected()) {
            return StartDownload.Rejected("Conéctate a Wi-Fi para reintentar (modo Solo Wi-Fi activado)")
        }
        if (settings.current().chargingOnly && !powerPolicy.isCharging()) {
            return StartDownload.Rejected("Conecta el cargador para reintentar (modo Solo cargando activado)")
        }
        val knownSource = existing.sourceId?.takeIf { it.isNotBlank() }?.let { sourceId ->
            ResolvedSource(
                sourceId = sourceId,
                title = existing.title,
                artist = existing.artist,
                durationMs = existing.durationMs,
                thumbnailUrl = existing.thumbnailUrl,
            )
        }
        downloadDao.delete(id)
        return startInternal(
            url = existing.sourceUrl,
            outputType = existing.outputType,
            knownSource = knownSource,
            playlistTitle = existing.playlistTitle,
            trackNumber = existing.trackNumber,
        )
    }

    override suspend fun delete(id: String) {
        if (jobs.containsKey(id)) return
        downloadDao.delete(id)
        progress.update { it - id }
    }

    override suspend fun clearFinished() {
        val finishedStates = DownloadState.entries.filter { it !in IN_FLIGHT_STATES }
        downloadDao.deleteByStates(finishedStates)
    }

    private fun syncForegroundService(
        activeTitle: String? = null,
        activeProgress: Float? = null,
        statusText: String? = null,
    ) {
        val count = jobs.size
        if (count <= 0) {
            serviceController.stop()
        } else {
            serviceController.updateState(count, activeTitle, activeProgress, statusText)
        }
    }

    override fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        engine.cancel(id)
        // The coroutine may be cancelled before it ever runs, so the row is closed here as well;
        // the update is a no-op for an attempt that already finished.
        applicationScope.scope.launch {
            val changed = downloadDao.failInStates(
                id = id,
                fromStates = IN_FLIGHT_STATES,
                state = DownloadState.CANCELED,
                errorMessage = CANCELLED_MESSAGE,
            )
            if (changed > 0) progress.update { it - id }
        }
    }

    override fun observeDecisions(): Flow<List<DuplicateDecision>> = decisions

    override fun resolveDuplicate(id: String, resolution: DuplicateResolution) {
        decisionSignals.remove(id)?.complete(resolution)
    }

    override suspend fun recoverInterrupted(): Int {
        // The rows are read before they are closed: afterwards they all say the same thing, and the
        // ones a previous launch already gave up on must not be picked up again.
        interruptedToResume = downloadDao.observeAll().first()
            .filter { it.state in IN_FLIGHT_STATES && !it.sourceId.isNullOrBlank() }
        return downloadDao.failAllInStates(
            fromStates = IN_FLIGHT_STATES,
            state = DownloadState.FAILED,
            errorMessage = INTERRUPTED_MESSAGE,
        )
    }

    override suspend fun resumeInterrupted(): Int {
        val pending = interruptedToResume
        interruptedToResume = emptyList()
        if (pending.isEmpty() || !settings.current().resumeInterrupted) return 0
        // Oldest first, so a playlist resumes in the order it was listed.
        return pending.sortedBy { it.createdAt }.count { row ->
            retry(row.id) is StartDownload.Started
        }
    }

    override fun cancelAll() {
        jobs.keys.toList().forEach(::cancel)
    }

    override fun resolveAllDuplicates(resolution: DuplicateResolution) {
        decisionSignals.keys.toList().forEach { id -> resolveDuplicate(id, resolution) }
    }

    override suspend fun purgeAbandonedStaging(): Int = withContext(Dispatchers.IO) {
        val inUse = activeStagingKeys()
        val now = clock()
        var removed = 0
        downloadRoot.directory.listFiles()?.filter { it.isDirectory }?.forEach { directory ->
            if (directory.name in inUse) return@forEach
            if (isAbandonedStaging(directory, now)) {
                if (directory.deleteRecursively()) removed++
            }
        }
        removed
    }

    override suspend fun temporaryStorageBytes(): Long = withContext(Dispatchers.IO) {
        val inUse = activeStagingKeys()
        downloadRoot.directory.listFiles()
            ?.filter { it.isDirectory && it.name !in inUse }
            ?.sumOf { directory -> directory.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            ?: 0L
    }

    override suspend fun clearTemporaryStorage(): Long = withContext(Dispatchers.IO) {
        val inUse = activeStagingKeys()
        var freed = 0L
        downloadRoot.directory.listFiles()?.filter { it.isDirectory && it.name !in inUse }?.forEach { directory ->
            val size = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (directory.deleteRecursively()) freed += size
        }
        freed
    }

    /** The staging folders that belong to a download running or waiting right now. */
    private suspend fun activeStagingKeys(): Set<String> =
        downloadDao.observeAll().first()
            .filter { it.state in IN_FLIGHT_STATES }
            .map { stagingKey(it.sourceUrl, it.outputType) }
            .toSet()

    /**
     * Reads the link, then downloads what it points at.
     *
     * The row already exists when this runs, so every outcome has somewhere to be recorded: a
     * single song keeps it, and a playlist replaces it with one row per entry.
     */
    private suspend fun run(
        id: String,
        url: String,
        sourceStreamId: String?,
        outputType: OutputType,
        videoQuality: VideoQuality?,
        subtitleLanguage: String?,
        selectedPlaylistEntryIds: Set<String>?,
        knownSource: ResolvedSource? = null,
        playlistTitle: String? = null,
        trackNumber: Int? = null,
    ) {
        val link = if (knownSource != null) {
            ResolvedLink.Track(knownSource)
        } else {
            // The row says what the attempt is doing: first it reads the link, and only then does it
            // wait its turn or come down.
            markInspecting(id)
            val resolvedLink = try {
                engine.resolve(url)
            } catch (cancellation: CancellationException) {
                markCancelled(id)
                throw cancellation
            } catch (error: Exception) {
                markFailed(id, error)
                return
            }
            // The link is read: the attempt now waits for its turn, or for the answer to the question
            // the screen may have to ask about it.
            markQueued(id)
            resolvedLink
        }
        when (link) {
            is ResolvedLink.Track ->
                attempt(
                    id = id,
                    url = url,
                    sourceStreamId = sourceStreamId,
                    resolved = link.source,
                    trackNumber = trackNumber,
                    playlistTitle = playlistTitle,
                    outputType = outputType,
                    videoQuality = videoQuality,
                    subtitleLanguage = subtitleLanguage,
                )

            is ResolvedLink.Playlist -> downloadPlaylist(
                placeholderId = id,
                playlist = link.playlist,
                outputType = outputType,
                selectedEntryIds = selectedPlaylistEntryIds,
            )
        }
    }

    /** Records that the attempt is reading the link the user pasted. */
    private suspend fun markInspecting(id: String) {
        val row = downloadDao.findById(id) ?: return
        downloadDao.upsert(row.copy(state = DownloadState.INSPECTING))
    }

    /** Records that the link is read and the attempt is waiting for its turn. */
    private suspend fun markQueued(id: String) {
        val row = downloadDao.findById(id) ?: return
        downloadDao.upsert(row.copy(state = DownloadState.QUEUED))
    }

    /**
     * Turns the row that held the playlist link into one row per entry, then launches them so
     * [gate] throttles concurrency to the user's max-concurrent-downloads setting.
     *
     * The rows are written before the first byte is asked for, so the list shows the whole
     * playlist at once instead of growing while the source answers.
     */
    private suspend fun downloadPlaylist(
        placeholderId: String,
        playlist: ResolvedPlaylist,
        outputType: OutputType,
        selectedEntryIds: Set<String>?,
    ) {
        val entries = if (selectedEntryIds == null) {
            playlist.entries
        } else {
            playlist.entries.filter { it.sourceId in selectedEntryIds }
        }
        if (entries.isEmpty()) {
            markFailed(placeholderId, DownloadEngineException("Esa playlist no tiene nada para descargar"))
            return
        }
        // The list appears atomically: a cancellation that lands while the rows are written must
        // not leave half a playlist behind.
        val rows = withContext(NonCancellable) {
            downloadDao.delete(placeholderId)
            val now = System.currentTimeMillis()
            entries.map { entry ->
                entry.toEntity(
                    createdAt = now - entry.index,
                    outputType = outputType,
                    qualityLabel = downloadQualityLabel(settings.current().copy(outputType = outputType)),
                    playlistTitle = playlist.title,
                )
                    .also { downloadDao.upsert(it) }
            }
        }
        supervisorScope {
            rows.zip(entries).forEach { (row, entry) ->
                val child = launch {
                    // An entry the user cancelled while it waited is already failed; the rest of
                    // the playlist still runs.
                    if (downloadDao.findById(row.id)?.state != DownloadState.QUEUED) return@launch
                    attempt(
                        id = row.id,
                        url = entry.url,
                        sourceStreamId = null,
                        resolved = entry.toResolvedSource(),
                        trackNumber = entry.index,
                        playlistTitle = playlist.title,
                        outputType = outputType,
                        // A list has no format list of its own, so no quality was pinned for it:
                        // every entry takes the best one the source sends under the ceiling. A
                        // list has no subtitle set of its own either.
                        videoQuality = null,
                        subtitleLanguage = null,
                    )
                }
                jobs[row.id] = child
                child.invokeOnCompletion {
                    jobs.remove(row.id)
                    syncForegroundService()
                }
            }
            syncForegroundService()
        }
    }

    private suspend fun attempt(
        id: String,
        url: String,
        sourceStreamId: String?,
        resolved: ResolvedSource,
        trackNumber: Int?,
        playlistTitle: String?,
        outputType: OutputType,
        videoQuality: VideoQuality?,
        subtitleLanguage: String?,
    ) {
        try {
            // The choices are read when the attempt starts, so changing them later applies to
            // the next download instead of rewriting one already in flight. The stream the
            // preview pinned and the entry's place in its playlist belong to this attempt alone,
            // so they ride along instead of being stored.
            val options = settings.current().copy(
                sourceStreamId = sourceStreamId,
                trackNumber = trackNumber,
                playlistTitle = playlistTitle,
                outputType = outputType,
                videoQuality = videoQuality,
                subtitleLanguage = subtitleLanguage,
            )
            if (!settleDuplicate(id, resolved, options)) return
            val queued = downloadDao.findById(id) ?: return
            // The app does not carry more downloads than the user allowed: this one waits here,
            // still queued, until a slot is free.
            gate.acquire()
            try {
                downloadDao.upsert(
                    queued.copy(
                        sourceId = resolved.sourceId,
                        title = resolved.title,
                        artist = resolved.artist,
                        durationMs = resolved.durationMs,
                        thumbnailUrl = resolved.thumbnailUrl,
                        state = DownloadState.DOWNLOADING,
                        // The settings may have moved since the row was written, so the quality
                        // is taken from the options this attempt really downloads with.
                        qualityLabel = downloadQualityLabel(options),
                    ),
                )

                val albumName = resolved.album?.takeIf { it.isNotBlank() }
                    ?: options.playlistTitle?.takeIf { it.isNotBlank() }
                    ?: ALBUM
                val resolvedTrackNumber = options.trackNumber ?: resolved.trackNumber
                val resolvedArtist = resolved.artist?.let { artist ->
                    if (options.cleanTitle || options.cleanFileName) {
                        cleanArtist(artist).ifBlank { artist }
                    } else {
                        artist
                    }
                }
                val resolvedOptions = options.copy(
                    trackNumber = resolvedTrackNumber,
                    artistOverride = resolvedArtist,
                )
                val directory = File(downloadRoot.directory, stagingKey(url, outputType))
                prepareStaging(directory)
                var keepStaging = false
                try {
                    val downloaded = downloadWithRetry(
                        url = url,
                        directory = directory,
                        options = resolvedOptions,
                        processId = id,
                        displayTitle = resolved.title,
                    )

                    // The file is there and the app is still working on it: the cover is checked
                    // and the file is delivered to the collection. The row says so before the
                    // check starts, because opening the produced file is part of finishing it.
                    downloadDao.updateProgress(
                        id = id,
                        state = DownloadState.POST_PROCESSING,
                        bytesWritten = downloaded.bytes,
                    )
                    syncForegroundService(
                        activeTitle = resolved.title,
                        activeProgress = null,
                        statusText = "Finalizando archivo…",
                    )

                    // The cover is embedded by the engine, so the only honest check is the produced
                    // file. It is inspected before publishing: the collection takes the bytes and the
                    // staging copy is deleted right after.
                    val coverMissing = options.embedCover && !coverInspector.hasEmbeddedCover(downloaded.file)
                    val warning = if (coverMissing) NO_COVER_WARNING else null
                    val actualQualityLabel = when (outputType) {
                        OutputType.VIDEO -> coverInspector.videoHeight(downloaded.file)
                            ?.let { height -> detectedVideoQualityLabel(height, downloaded.extension) }

                        OutputType.AUDIO -> coverInspector.audioBitrateKbps(downloaded.file)
                            ?.let { kbps -> detectedAudioQualityLabel(kbps, downloaded.extension) }
                    }

                    if (outputType == OutputType.AUDIO && options.embedLyrics) {
                        val queryTitle = cleanTitle(resolved.title).ifBlank { resolved.title }
                        val queryArtist = resolved.artist?.let { cleanArtist(it).ifBlank { it } }
                        runCatching {
                            val result = lyricsProvider?.fetchLyrics(
                                title = queryTitle,
                                artist = queryArtist,
                                durationMs = resolved.durationMs ?: 0L,
                            )
                            val lyricsText = result?.pick(options.lyricsMode)
                            if (!lyricsText.isNullOrBlank()) {
                                lyricsEmbedder?.embedInFile(downloaded.file, lyricsText)
                            }
                        }
                    }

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
                                album = albumName,
                                durationMs = resolved.durationMs ?: 0L,
                                fileName = deliveryName(
                                    pattern = options.namePattern,
                                    title = publishedTitle,
                                    artist = publishedArtist,
                                    // A single video has no position of its own; a playlist entry
                                    // carries the one the source listed it under.
                                    trackNumber = resolvedTrackNumber,
                                    extension = downloaded.extension,
                                ),
                                folder = deliveryFolder(
                                    layout = options.folderLayout,
                                    artist = publishedArtist,
                                    album = albumName,
                                    playlist = options.playlistTitle,
                                    outputType = outputType,
                                    customRoot = if (outputType == OutputType.AUDIO) {
                                        options.audioFolder
                                    } else {
                                        options.videoFolder
                                    },
                                ),
                                trackNumber = resolvedTrackNumber,
                                outputType = outputType,
                            ),
                        )
                        // The file is already in the user's collection at this point. Recording it has
                        // to survive a cancellation that lands right here, or the collection keeps a
                        // file no attempt points at, while the list shows a cancelled download that
                        // left nothing.
                        withContext(NonCancellable) {
                            actualQualityLabel?.let { downloadDao.updateQualityLabel(id, it) }
                            downloadDao.updateCompleted(
                                id = id,
                                state = DownloadState.COMPLETED,
                                destinationUri = uri,
                                bytesWritten = downloaded.bytes,
                                warning = warning,
                            )
                        }
                        progress.update { it + (id to 1f) }
                        transferStats.update { it - id }
                        serviceController.notifyCompleted(
                            id = id,
                            title = publishedTitle,
                            qualityLabel = actualQualityLabel,
                        )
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
            } finally {
                // The slot goes back even when the download was cancelled, or the app would keep
                // waiting for a download that is never going to run.
                withContext(NonCancellable) { gate.release() }
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                val changed = downloadDao.failInStates(
                    id = id,
                    fromStates = IN_FLIGHT_STATES,
                    state = DownloadState.CANCELED,
                    errorMessage = CANCELLED_MESSAGE,
                )
                if (changed > 0) progress.update { it - id }
            }
            throw cancellation
        } catch (error: Exception) {
            val message = error.message ?: "La descarga falló"
            downloadDao.updateFailed(id, DownloadState.FAILED, message)
            progress.update { it + (id to 0f) }
            transferStats.update { it - id }
            val title = downloadDao.findById(id)?.title ?: "Descarga"
            serviceController.notifyFailed(id, title, message)
        }
    }

    /** Records that the link could not be read, on the row that was waiting for it. */
    private suspend fun markFailed(id: String, error: Exception) {
        val message = error.message ?: "La descarga falló"
        downloadDao.updateFailed(id, DownloadState.FAILED, message)
        progress.update { it + (id to 0f) }
        val title = downloadDao.findById(id)?.title ?: "Descarga"
        serviceController.notifyFailed(id, title, message)
    }

    /** Closes a row whose read was cancelled before anything was downloaded. */
    private suspend fun markCancelled(id: String) {
        withContext(NonCancellable) {
            val changed = downloadDao.failInStates(
                id = id,
                fromStates = IN_FLIGHT_STATES,
                state = DownloadState.CANCELED,
                errorMessage = CANCELLED_MESSAGE,
            )
            if (changed > 0) progress.update { it - id }
        }
    }

    /**
     * Runs the download, and once more when the first attempt fails.
     *
     * The source drops a connection often enough that the user's own script tries again; a second
     * attempt costs nothing after a failure, and the failed attempt left nothing usable behind, so
     * the retry starts in the same folder. A cancellation is the user's own answer, not a failure,
     * and is never retried. When the second attempt fails too, its error is the one the user sees:
     * the staging copy is deleted on the way out, so nothing of the attempt stays behind.
     */
    private suspend fun downloadWithRetry(
        url: String,
        directory: File,
        options: DownloadOptions,
        processId: String,
        displayTitle: String,
    ): DownloadedFile {
        var lastError: Exception? = null
        repeat(MAX_DOWNLOAD_ATTEMPTS) {
            try {
                return engine.download(
                    url = url,
                    destination = directory,
                    options = options,
                    processId = processId,
                    onProgress = { fraction ->
                        progress.update { current -> current + (processId to fraction) }
                        syncForegroundService(
                            activeTitle = displayTitle,
                            activeProgress = fraction,
                            statusText = transferStats.value[processId],
                        )
                    },
                    onTransferStats = { stats ->
                        if (stats != null) {
                            transferStats.update { current -> current + (processId to stats) }
                        }
                    },
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                lastError = error
                // The next attempt needs the folder empty: a half-written file next to the new
                // one would be picked as the produced file, or read as a finished download.
                directory.deleteRecursively()
            }
        }
        throw lastError ?: DownloadEngineException("La descarga falló")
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
            outputType = options.outputType,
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

    /**
     * Closes an attempt the user did not let through.
     *
     * Backing out of the question is a cancellation, so the row says so: the user stopped it,
     * nothing failed. The skip answer is a decision about the file, and it keeps the reason it
     * carries.
     */
    private suspend fun stopDuplicate(id: String, message: String) {
        withContext(NonCancellable) {
            downloadDao.updateFailed(id, DownloadState.CANCELED, message)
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

/** The row a playlist entry starts life as, before its first byte is asked for. */
private fun PlaylistEntry.toEntity(
    createdAt: Long,
    outputType: OutputType,
    qualityLabel: String?,
    playlistTitle: String?,
): DownloadEntity = DownloadEntity(
    id = UUID.randomUUID().toString(),
    sourceUrl = url,
    sourceId = sourceId,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = null,
    state = DownloadState.QUEUED,
    bytesWritten = 0,
    destinationUri = null,
    errorMessage = null,
    warning = null,
    outputType = outputType,
    qualityLabel = qualityLabel,
    createdAt = createdAt,
    playlistTitle = playlistTitle,
    trackNumber = index,
)

/**
 * What the listing already told the app, in the shape the download flow reads.
 *
 * The entry is not resolved a second time: the playlist listing is the source's own answer, and
 * asking again would only add a request per song.
 */
private fun PlaylistEntry.toResolvedSource(): ResolvedSource = ResolvedSource(
    sourceId = sourceId,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = null,
)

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
    outputType = outputType,
    qualityLabel = qualityLabel,
    createdAt = createdAt,
)

private const val ALBUM = "SoundReel"
private const val NO_COVER_WARNING = "Guardado sin carátula"
private const val CANCELLED_MESSAGE = "Cancelada"
private const val DUPLICATE_MESSAGE = "Esa canción ya está en tu colección"
private const val INTERRUPTED_MESSAGE = "La app se cerró antes de terminar la descarga"

/** One try, plus the one retry S14 asks for. */
private const val MAX_DOWNLOAD_ATTEMPTS = 2
