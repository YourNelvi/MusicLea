package com.musiclea.app.data.download

import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The internal states of a download, as section 5 of the specification names them.
 *
 * The row has to say what the attempt is really doing: reading the link, bringing the file
 * down, finishing it, or having been cancelled. A cancelled attempt is not a failed one, so
 * the two are kept apart.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadLifecycleStatesTest {

    private val dao = FakeDownloadDao()
    private val engine = FakeDownloadEngine()
    private val publisher = FakeMediaPublisher()
    private val settings = FakeDownloadSettings(
        DownloadOptions(maxConcurrentDownloads = MaxConcurrentDownloads.TWO),
    )
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-lifecycle-states")
    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `the row says it is reading the link while the source answers`() = runTest {
        engine.gate = kotlinx.coroutines.CompletableDeferred()
        val repository = repository()
        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(DownloadState.INSPECTING, dao.snapshot().single().state)

        engine.gate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `the row says it is downloading while the file comes down`() = runTest {
        engine.downloadGate = kotlinx.coroutines.CompletableDeferred()
        val repository = repository()
        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(DownloadState.DOWNLOADING, dao.snapshot().single().state)

        engine.downloadGate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `the row says it is finishing the file while it is published`() = runTest {
        dao.completeGate = kotlinx.coroutines.CompletableDeferred()
        val repository = repository()
        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(DownloadState.POST_PROCESSING, dao.snapshot().single().state)

        dao.completeGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(DownloadState.COMPLETED, dao.snapshot().single().state)
    }

    @Test
    fun `a cancelled attempt says cancelled and not failed`() = runTest {
        engine.downloadGate = kotlinx.coroutines.CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()

        repository.cancel(started.id)
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, row.state)
        assertEquals("Cancelada", row.errorMessage)

        engine.downloadGate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `an attempt that waits for a slot says it is waiting to start`() = runTest {
        // The first two attempts hold the slots the gate has while their files come down.
        engine.downloadGate = kotlinx.coroutines.CompletableDeferred()
        val repository = repository()
        repository.start("https://example.com/first")
        repository.start("https://example.com/second")
        advanceUntilIdle()

        repository.start("https://example.com/third")
        advanceUntilIdle()

        val waiting = dao.snapshot().first { it.sourceUrl.endsWith("third") }
        assertEquals(DownloadState.QUEUED, waiting.state)

        engine.downloadGate?.complete(Unit)
        advanceUntilIdle()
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
}
