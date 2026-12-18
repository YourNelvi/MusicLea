package com.musiclea.app.data.download

import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedPlaylist
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pins that the quality label is written on the row from the first moment and on every entry of
 * a playlist, not only on the single link that starts downloading.
 *
 * A finished download keeps saying how it was made, so the label cannot wait for the engine to
 * answer or live only on the row the user happened to start: the settings may have moved by
 * then, and a playlist is many rows that never had a start of their own.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadQualityStorageTest {

    private val dao = FakeDownloadDao()
    private val engine = FakeDownloadEngine()
    private val publisher = FakeMediaPublisher()
    private val cover = FakeCoverInspector()
    private val settings = FakeDownloadSettings()
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-quality-storage")

    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `the row carries the label before the link is read and follows the options it downloads with`() = runTest {
        val resolveGate = CompletableDeferred<Unit>()
        engine.gate = resolveGate
        settings.update { it.copy(format = AudioFormat.M4A, quality = AudioQuality.Q128) }
        val repository = repository()

        repository.start("https://example.com/song")

        // The row already says how the file will be made, before the source answered.
        assertEquals("M4A · 128 kbps", dao.snapshot().single().qualityLabel)

        // The settings move while the link is being read: the row follows the options the
        // attempt really downloads with, not the ones it was queued under.
        settings.update { it.copy(format = AudioFormat.OPUS, quality = AudioQuality.Q96) }
        resolveGate.complete(Unit)
        advanceUntilIdle()

        assertEquals("Opus · 96 kbps", dao.snapshot().single().qualityLabel)
    }

    @Test
    fun `every playlist entry carries the label`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Playlist",
            entries = listOf(
                PlaylistEntry(1, "one", "https://example.com/one", "One", "Artist", 1_000),
                PlaylistEntry(2, "two", "https://example.com/two", "Two", "Artist", 2_000),
            ),
        )
        settings.update { it.copy(format = AudioFormat.M4A, quality = AudioQuality.Q160) }
        val repository = repository()

        repository.start("https://example.com/playlist")
        advanceUntilIdle()

        val rows = dao.snapshot()
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.qualityLabel == "M4A · 160 kbps" })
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
            coverInspector = cover,
            settings = settings,
            applicationScope = applicationScope,
            downloadRoot = DownloadRoot(root),
        )
    }
}
