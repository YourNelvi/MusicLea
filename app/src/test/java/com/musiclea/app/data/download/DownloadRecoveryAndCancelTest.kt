package com.musiclea.app.data.download

import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * S12: recovery of attempts a dead process left behind, and cancellation.
 *
 * Kept apart from the original suite so the boundary cases have room to be explicit. The engine
 * gates the download so the RUNNING state can be observed before the cancel arrives; the original
 * fake gates resolution instead.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadRecoveryAndCancelTest {

    private val dao = FakeDownloadDao()
    private val engine = GatedDownloadEngine()
    private val publisher = FakeMediaPublisher()
    private val settings = FakeDownloadSettings()
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-recovery-cancel")
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `recovery marks only queued and running rows failed with the exact message`() = runTest {
        val queued = row("queued", DownloadState.QUEUED)
            .copy(title = "Queued song", bytesWritten = 7L, createdAt = 123L)
        val completed = row("done", DownloadState.COMPLETED, url = "https://example.com/done")
            .copy(destinationUri = "content://media/external/audio/media/9", bytesWritten = 42L)
        val failed = row("failed", DownloadState.FAILED, url = "https://example.com/failed")
            .copy(errorMessage = "HTTP Error 403")
        dao.upsert(queued)
        dao.upsert(row("running", DownloadState.DOWNLOADING))
        dao.upsert(completed)
        dao.upsert(failed)

        val recovered = repository().recoverInterrupted()

        assertEquals(2, recovered)
        val rows = dao.snapshot().associateBy { it.id }
        assertEquals(DownloadState.FAILED, rows.getValue("queued").state)
        assertEquals("La app se cerró antes de terminar la descarga", rows.getValue("queued").errorMessage)
        assertEquals("Queued song", rows.getValue("queued").title)
        assertEquals(7L, rows.getValue("queued").bytesWritten)
        assertEquals(123L, rows.getValue("queued").createdAt)
        assertEquals(DownloadState.FAILED, rows.getValue("running").state)
        assertEquals("La app se cerró antes de terminar la descarga", rows.getValue("running").errorMessage)
        assertEquals(completed, rows.getValue("done"))
        assertEquals(failed, rows.getValue("failed"))
    }

    @Test
    fun `recovery of an empty table returns zero`() = runTest {
        assertEquals(0, repository().recoverInterrupted())
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun `recovery changes nothing when no row is active`() = runTest {
        dao.upsert(row("done", DownloadState.COMPLETED).copy(destinationUri = "content://x", bytesWritten = 1L))
        dao.upsert(row("failed", DownloadState.FAILED).copy(errorMessage = "HTTP Error 403"))
        val before = dao.snapshot().sortedBy { it.id }

        assertEquals(0, repository().recoverInterrupted())

        assertEquals(before, dao.snapshot().sortedBy { it.id })
    }

    @Test
    fun `recovery frees the link and a second recovery is a no-op`() = runTest {
        dao.upsert(row("stuck", DownloadState.DOWNLOADING))
        val repository = repository()

        assertEquals(1, repository.recoverInterrupted())
        assertEquals(0, repository.recoverInterrupted())

        assertTrue(repository.start("https://example.com/song") is StartDownload.Started)
    }

    @Test
    fun `cancel before the job runs records Cancelled and never resolves`() = runTest {
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started

        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(started.id, row.id)
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelada", row.errorMessage)
        assertEquals(0, engine.resolveCalls)
        assertEquals(listOf(started.id), engine.cancelled)
        assertTrue(repository.observeProgress().first().isEmpty())
    }

    @Test
    fun `cancel while the link is still resolving records Cancelled`() = runTest {
        engine.resolveGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(DownloadState.INSPECTING, dao.snapshot().single().state)

        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelada", row.errorMessage)
    }

    @Test
    fun `cancel while the download is running records Cancelled and frees the link`() = runTest {
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(DownloadState.DOWNLOADING, dao.snapshot().single().state)

        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelada", row.errorMessage)
        assertEquals(listOf(started.id), engine.cancelled)
        assertTrue(repository.observeProgress().first().isEmpty())

        engine.downloadGate = null
        assertTrue(repository.start("https://example.com/song") is StartDownload.Started)
        advanceUntilIdle()
    }

    @Test
    fun `cancel of a completed attempt changes nothing`() = runTest {
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        val before = dao.snapshot().single()
        assertEquals(DownloadState.COMPLETED, before.state)

        repository.cancel(started.id)
        advanceUntilIdle()

        assertEquals(before, dao.snapshot().single())
        assertNull(dao.snapshot().single().errorMessage)
        assertEquals("content://media/external/audio/media/1", dao.snapshot().single().destinationUri)
    }

    @Test
    fun `cancel of a failed attempt keeps the original reason`() = runTest {
        engine.downloadError = IllegalStateException("The source is not available")
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        val before = dao.snapshot().single()
        assertEquals("The source is not available", before.errorMessage)

        repository.cancel(started.id)
        advanceUntilIdle()

        assertEquals(before, dao.snapshot().single())
    }

    @Test
    fun `cancel of a recovered attempt keeps the recovery message`() = runTest {
        dao.upsert(row("stuck", DownloadState.DOWNLOADING))
        val repository = repository()
        repository.recoverInterrupted()

        repository.cancel("stuck")
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.FAILED, row.state)
        assertEquals("La app se cerró antes de terminar la descarga", row.errorMessage)
    }

    @Test
    fun `cancel of an unknown id records nothing`() = runTest {
        val repository = repository()

        repository.cancel("missing")
        advanceUntilIdle()

        assertTrue(dao.snapshot().isEmpty())
        assertEquals(listOf("missing"), engine.cancelled)
    }

    @Test
    fun `cancel twice leaves one Cancelled row`() = runTest {
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()

        repository.cancel(started.id)
        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelada", row.errorMessage)
    }

    @Test
    fun `cancel affects only the target attempt`() = runTest {
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val a = repository.start("https://example.com/a") as StartDownload.Started
        val b = repository.start("https://example.com/b") as StartDownload.Started
        advanceUntilIdle()

        repository.cancel(a.id)
        advanceUntilIdle()

        val rows = dao.snapshot().associateBy { it.id }
        assertEquals(DownloadState.CANCELED, rows.getValue(a.id).state)
        assertEquals("Cancelada", rows.getValue(a.id).errorMessage)
        assertEquals(DownloadState.DOWNLOADING, rows.getValue(b.id).state)
        assertNull(rows.getValue(b.id).errorMessage)

        engine.downloadGate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `cancel removes the in-memory progress of the attempt`() = runTest {
        engine.progress = listOf(0.5f)
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(0.5f, repository.observeProgress().first()[started.id])

        repository.cancel(started.id)
        advanceUntilIdle()

        assertFalse(repository.observeProgress().first().containsKey(started.id))
    }

    private fun TestScope.repository(): OfflineDownloadRepository {
        val applicationScope = ApplicationScope(
            CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
        )
        scope = applicationScope.scope
        return OfflineDownloadRepository(
            downloadDao = dao,
            engine = engine,
            publisher = publisher,
            coverInspector = FakeCoverInspector(),
            settings = settings,
            applicationScope = applicationScope,
            downloadRoot = DownloadRoot(root),
        )
    }

    private fun row(
        id: String,
        state: DownloadState,
        url: String = "https://example.com/song",
    ): DownloadEntity = DownloadEntity(
        id = id,
        sourceUrl = url,
        sourceId = null,
        title = url,
        artist = null,
        durationMs = null,
        thumbnailUrl = null,
        state = state,
        bytesWritten = 0,
        destinationUri = null,
        errorMessage = null,
        createdAt = 0L,
    )
}

/** A download that can be held open in the download step, so RUNNING can be observed. */
private class GatedDownloadEngine : DownloadEngine {
    var resolveGate: CompletableDeferred<Unit>? = null
    var downloadGate: CompletableDeferred<Unit>? = null
    var resolveError: Exception? = null
    var downloadError: Exception? = null
    var resolveCalls = 0
    var progress: List<Float> = emptyList()
    val cancelled = mutableListOf<String>()

    override suspend fun resolve(url: String): ResolvedLink {
        resolveCalls++
        resolveError?.let { throw it }
        resolveGate?.await()
        return ResolvedLink.Track(
            ResolvedSource(
                sourceId = "source-1",
                title = "Song",
                artist = "Artist",
                durationMs = 1_000L,
                thumbnailUrl = null,
            ),
        )
    }

    override suspend fun listSubtitles(url: String): List<SubtitleTrack> = emptyList()

    override suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile {
        downloadError?.let { throw it }
        progress.forEach(onProgress)
        downloadGate?.await()
        destination.mkdirs()
        val file = File(destination, "file.m4a").apply { writeText("audio") }
        return DownloadedFile(file, "m4a", file.length())
    }

    override fun cancel(processId: String): Boolean {
        cancelled += processId
        return true
    }

    override fun version(): String? = null

    override suspend fun update(): EngineUpdate = EngineUpdate.AlreadyCurrent
}

