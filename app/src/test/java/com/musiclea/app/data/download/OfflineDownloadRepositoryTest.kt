package com.musiclea.app.data.download

import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineDownloadRepositoryTest {

    private val dao = FakeDownloadDao()
    private val engine = FakeDownloadEngine()
    private val publisher = FakeMediaPublisher()
    private val settings = FakeDownloadSettings()
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-downloads")

    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `a download that works ends completed and published`() = runTest {
        val repository = repository()

        val result = repository.start("https://example.com/song")

        assertTrue(result is StartDownload.Started)
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.COMPLETED, attempt.state)
        assertEquals("content://media/external/audio/media/1", attempt.destinationUri)
        assertEquals("Song", attempt.title)
        assertEquals("Artist", attempt.artist)
        assertEquals(5L, attempt.bytesWritten)
        assertNotNull(publisher.publishedFile)
    }

    @Test
    fun `the published file carries the resolved title and artist`() = runTest {
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val metadata = publisher.publishedMetadata!!
        assertEquals("Song", metadata.title)
        assertEquals("Artist", metadata.artist)
        assertEquals("MusicLea", metadata.album)
        assertEquals(1_000L, metadata.durationMs)
    }

    @Test
    fun `a link that is not a link is rejected before any work is scheduled`() = runTest {
        val repository = repository()

        val result = repository.start("not a link")

        assertEquals(StartDownload.Rejected("That does not look like a link"), result)
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun `the same link cannot be downloaded twice at once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        engine.gate = gate
        val repository = repository()

        val first = repository.start("https://example.com/song")
        assertTrue(first is StartDownload.Started)

        val second = repository.start("https://example.com/song")

        assertEquals(StartDownload.Rejected("That link is already downloading"), second)
        assertEquals(1, dao.snapshot().size)

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `a failure is recorded with the reason`() = runTest {
        engine.downloadError = IllegalStateException("The source is not available")
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.FAILED, attempt.state)
        assertEquals("The source is not available", attempt.errorMessage)
        assertNull(publisher.publishedFile)
    }

    @Test
    fun `a source that cannot be read is recorded as a failure`() = runTest {
        engine.resolveError = IllegalStateException("Unsupported link")
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.FAILED, attempt.state)
        assertEquals("Unsupported link", attempt.errorMessage)
    }

    @Test
    fun `the progress of a running download is reported`() = runTest {
        engine.reportsProgress(0.25f, 0.75f)
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val id = dao.snapshot().single().id
        assertEquals(1f, repository.observeProgress().first()[id] ?: 0f, 0.001f)
    }

    @Test
    fun `the download uses the choices in force when it starts`() = runTest {
        settings.setFormat(AudioFormat.FLAC)
        settings.setQuality(AudioQuality.HIGH)
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(
            DownloadOptions(format = AudioFormat.FLAC, quality = AudioQuality.HIGH),
            engine.requestedOptions,
        )
    }

    @Test
    fun `only http links are accepted`() {
        assertTrue(isSupportedUrl("https://example.com"))
        assertTrue(isSupportedUrl("http://example.com"))
        assertTrue(isSupportedUrl("HTTPS://EXAMPLE.COM"))
        assertTrue(!isSupportedUrl("ftp://example.com"))
        assertTrue(!isSupportedUrl("example.com"))
        assertTrue(!isSupportedUrl(""))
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
            settings = settings,
            applicationScope = applicationScope,
            downloadRoot = DownloadRoot(root),
        )
    }
}
