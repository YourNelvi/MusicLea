package com.musiclea.app.data.download

import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.data.local.DownloadStateConverter
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.DuplicateResolution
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pins the queue states of section 5 beyond the converter: recovery of every active state, the
 * active-link guard, the full walk of an attempt and the cancellation from the internal states.
 * A legacy name reads back as its modern state, and a finished or cancelled link can start again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueStateTransitionsTest {

    private val dao = FakeDownloadDao()
    private val engine = FakeDownloadEngine()
    private val publisher = FakeMediaPublisher()
    private val settings = FakeDownloadSettings(
        DownloadOptions(maxConcurrentDownloads = MaxConcurrentDownloads.TWO),
    )
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-queue-state-probes")
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `the seven spec states round-trip through the converter`() {
        val converter = DownloadStateConverter()
        val spec = listOf(
            DownloadState.QUEUED,
            DownloadState.INSPECTING,
            DownloadState.DOWNLOADING,
            DownloadState.POST_PROCESSING,
            DownloadState.COMPLETED,
            DownloadState.FAILED,
            DownloadState.CANCELED,
        )
        assertEquals(spec, DownloadState.entries.toList())
        spec.forEach { state ->
            assertEquals(state.name, converter.fromState(state))
            assertEquals(state, converter.toState(state.name))
        }
    }

    @Test
    fun `legacy RUNNING reads as DOWNLOADING and anything unknown reads as QUEUED`() {
        val converter = DownloadStateConverter()
        assertEquals(DownloadState.DOWNLOADING, converter.toState("RUNNING"))
        assertEquals(DownloadState.QUEUED, converter.toState("running"))
        assertEquals(DownloadState.QUEUED, converter.toState("STUCK"))
        assertEquals(DownloadState.QUEUED, converter.toState(""))
        assertEquals(DownloadState.QUEUED, converter.toState("QUEUED "))
        assertEquals(DownloadState.CANCELED, converter.toState("CANCELED"))
        assertEquals(DownloadState.INSPECTING, converter.toState("INSPECTING"))
        assertEquals(DownloadState.POST_PROCESSING, converter.toState("POST_PROCESSING"))
    }

    @Test
    fun `recovery closes every active state as failed and leaves ended rows alone`() = runTest {
        val ended = listOf(
            DownloadState.COMPLETED,
            DownloadState.FAILED,
            DownloadState.CANCELED,
        ).associate { state ->
            val row = row("ended-${state.name}", state, url = "https://example.com/${state.name}")
            dao.upsert(row)
            state to row
        }
        val active = listOf(
            DownloadState.QUEUED,
            DownloadState.INSPECTING,
            DownloadState.DOWNLOADING,
            DownloadState.POST_PROCESSING,
        )
        active.forEach { state ->
            dao.upsert(row("active-${state.name}", state, url = "https://example.com/${state.name}"))
        }

        val recovered = repository().recoverInterrupted()

        assertEquals(4, recovered)
        val rows = dao.snapshot().associateBy { it.id }
        active.forEach { state ->
            val row = rows.getValue("active-${state.name}")
            assertEquals(DownloadState.FAILED, row.state)
            assertEquals("The app closed before the download finished", row.errorMessage)
        }
        ended.forEach { (state, before) -> assertEquals(before, rows.getValue("ended-${state.name}")) }
    }

    @Test
    fun `every active state blocks its link and an ended state does not`() = runTest {
        val active = listOf(
            DownloadState.QUEUED,
            DownloadState.INSPECTING,
            DownloadState.DOWNLOADING,
            DownloadState.POST_PROCESSING,
        )
        active.forEach { state ->
            val url = "https://example.com/${state.name}"
            dao.upsert(row("row-${state.name}", state, url = url))
            val result = repository().start(url)
            assertTrue(
                "$state must keep its link busy, got $result",
                result is StartDownload.Rejected && result.reason == "Ese enlace ya se está descargando",
            )
        }
        listOf(DownloadState.COMPLETED, DownloadState.FAILED, DownloadState.CANCELED).forEach { state ->
            val url = "https://example.com/${state.name}"
            dao.upsert(row("row-${state.name}", state, url = url))
            val result = repository().start(url)
            assertTrue("$state must free its link, got $result", result is StartDownload.Started)
        }
    }

    @Test
    fun `an attempt walks inspecting then queued then downloading then post-processing then completed`() =
        runTest {
            val repository = repository()
            engine.gate = CompletableDeferred()
            engine.downloadGate = CompletableDeferred()
            dao.completeGate = CompletableDeferred()
            val started = repository.start("https://example.com/song") as StartDownload.Started
            advanceUntilIdle()
            assertEquals(DownloadState.INSPECTING, dao.snapshot().single().state)

            engine.gate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(DownloadState.DOWNLOADING, dao.snapshot().single().state)

            engine.downloadGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(DownloadState.POST_PROCESSING, dao.snapshot().single().state)

            dao.completeGate?.complete(Unit)
            advanceUntilIdle()
            assertEquals(DownloadState.COMPLETED, dao.snapshot().single().state)
            assertEquals(started.id, dao.snapshot().single().id)
        }

    @Test
    fun `an attempt waiting for a slot after its read stays queued and can be cancelled`() = runTest {
        val repository = repository()
        engine.downloadGate = CompletableDeferred()
        repository.start("https://example.com/first")
        repository.start("https://example.com/second")
        advanceUntilIdle()
        assertEquals(
            setOf(DownloadState.DOWNLOADING),
            dao.snapshot().map { it.state }.toSet(),
        )

        engine.gate = CompletableDeferred()
        val third = repository.start("https://example.com/third") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(
            DownloadState.INSPECTING,
            dao.snapshot().first { it.id == third.id }.state,
        )

        engine.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            DownloadState.QUEUED,
            dao.snapshot().first { it.id == third.id }.state,
        )

        repository.cancel(third.id)
        advanceUntilIdle()
        val cancelled = dao.snapshot().first { it.id == third.id }
        assertEquals(DownloadState.CANCELED, cancelled.state)
        assertEquals("Cancelled", cancelled.errorMessage)
        assertTrue(
            "the other two attempts keep going",
            dao.snapshot().filter { it.id != third.id }.all { it.state == DownloadState.DOWNLOADING },
        )

        engine.downloadGate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `cancelling while the link is read records CANCELED and frees the link`() = runTest {
        val repository = repository()
        engine.gate = CompletableDeferred()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(DownloadState.INSPECTING, dao.snapshot().single().state)

        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelled", row.errorMessage)
        assertTrue(repository.start("https://example.com/song") is StartDownload.Started)
    }

    @Test
    fun `backing out of the duplicate question records CANCELED with the cancelled reason`() = runTest {
        dao.upsert(row("old", DownloadState.COMPLETED).copy(sourceId = "source-1", title = "Song"))
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        assertEquals(DownloadState.QUEUED, dao.snapshot().first { it.id == started.id }.state)

        repository.resolveDuplicate(started.id, DuplicateResolution.CANCEL)
        advanceUntilIdle()

        val attempt = dao.snapshot().first { it.id == started.id }
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Cancelled", attempt.errorMessage)
        assertNull(engine.requestedOptions)
    }

    @Test
    fun `the skip policy records CANCELED with the duplicate reason`() = runTest {
        dao.upsert(row("old", DownloadState.COMPLETED).copy(sourceId = "source-1", title = "Song"))
        settings.update { it.copy(duplicatePolicy = DuplicatePolicy.SKIP) }
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started

        advanceUntilIdle()

        val attempt = dao.snapshot().first { it.id == started.id }
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("That song is already in your collection", attempt.errorMessage)
        assertNull(engine.requestedOptions)
    }

    @Test
    fun `cancelling a completed or failed row changes nothing`() = runTest {
        val repository = repository()
        val done = repository.start("https://example.com/done") as StartDownload.Started
        advanceUntilIdle()
        val completedBefore = dao.snapshot().first { it.id == done.id }
        assertEquals(DownloadState.COMPLETED, completedBefore.state)
        repository.cancel(done.id)
        advanceUntilIdle()
        assertEquals(completedBefore, dao.snapshot().first { it.id == done.id })

        // The finished row would otherwise be the duplicate the next attempt asks about.
        dao.delete(done.id)
        engine.downloadError = IllegalStateException("The source is not available")
        val failed = repository.start("https://example.com/failed") as StartDownload.Started
        advanceUntilIdle()
        val failedBefore = dao.snapshot().first { it.id == failed.id }
        assertEquals(DownloadState.FAILED, failedBefore.state)
        repository.cancel(failed.id)
        advanceUntilIdle()
        assertEquals(failedBefore, dao.snapshot().first { it.id == failed.id })
    }

    @Test
    fun `a cancelled attempt can be started again on the same link`() = runTest {
        val repository = repository()
        engine.downloadGate = CompletableDeferred()
        val first = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        repository.cancel(first.id)
        advanceUntilIdle()
        assertEquals(
            DownloadState.CANCELED,
            dao.snapshot().first { it.id == first.id }.state,
        )

        engine.downloadGate = null
        assertTrue(repository.start("https://example.com/song") is StartDownload.Started)
        advanceUntilIdle()
        assertEquals(
            DownloadState.COMPLETED,
            dao.snapshot().first { it.id != first.id }.state,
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
        warning = null,
        createdAt = 0L,
    )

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
}