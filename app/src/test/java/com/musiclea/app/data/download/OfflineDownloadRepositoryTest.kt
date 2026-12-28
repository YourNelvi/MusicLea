package com.musiclea.app.data.download

import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.di.ApplicationScope
import com.musiclea.app.di.DownloadRoot
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.model.IN_FLIGHT_STATES
import com.musiclea.app.domain.repository.DuplicateResolution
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
    private val cover = FakeCoverInspector()
    private val settings = FakeDownloadSettings()
    private val root = File(System.getProperty("java.io.tmpdir"), "musiclea-downloads")

    private var scope: CoroutineScope? = null

    @After
    fun tearDown() {
        scope?.cancel()
        root.deleteRecursively()
    }

    @Test
    fun `only the allowed number of downloads run at once`() = runTest {
        val hold = CompletableDeferred<Unit>()
        engine.downloadGate = hold
        settings.update { it.copy(maxConcurrentDownloads = MaxConcurrentDownloads.TWO) }
        val repository = repository()

        repository.start("https://example.com/one", null)
        repository.start("https://example.com/two", null)
        repository.start("https://example.com/three", null)
        advanceUntilIdle()

        assertEquals(2, engine.downloadCount)
        assertEquals(DownloadState.QUEUED, dao.snapshot().first { it.sourceUrl.endsWith("three") }.state)

        hold.complete(Unit)
        advanceUntilIdle()

        assertEquals(3, engine.downloadCount)
    }

    @Test
    fun `a video download carries the medium and the quality to the engine`() = runTest {
        val repository = repository()
        val quality = VideoQuality(
            formatId = "137",
            height = 1080,
            container = "mp4",
            hasVideo = true,
            hasAudio = false,
            sizeBytes = null,
        )

        repository.start("https://example.com/clip", null, OutputType.VIDEO, quality)
        advanceUntilIdle()

        assertEquals(OutputType.VIDEO, engine.requestedOptions?.outputType)
        assertEquals(quality, engine.requestedOptions?.videoQuality)
        assertEquals(OutputType.VIDEO, publisher.publishedMetadata?.outputType)
        assertTrue(
            "the video did not land under the movies collection",
            publisher.publishedMetadata?.folder?.startsWith("Movies/SoundReel") == true,
        )
    }

    @Test
    fun `an audio attempt records the quality it was produced with`() = runTest {
        settings.update { it.copy(format = AudioFormat.M4A, quality = AudioQuality.Q128) }
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals("M4A · 128 kbps", dao.snapshot().single().qualityLabel)
    }

    @Test
    fun `a video attempt records the resolution and the container that were pinned`() = runTest {
        val repository = repository()
        val quality = VideoQuality(
            formatId = "137",
            height = 1080,
            container = "mp4",
            hasVideo = true,
            hasAudio = false,
            sizeBytes = null,
        )

        repository.start("https://example.com/clip", null, OutputType.VIDEO, quality)
        advanceUntilIdle()

        assertEquals("1080p · MP4", dao.snapshot().single().qualityLabel)
    }

    @Test
    fun `a video attempt without a pinned resolution records the ceiling it chose under`() = runTest {
        settings.update { it.copy(resolutionCap = ResolutionCap.P720) }
        val repository = repository()

        repository.start("https://example.com/clip", null, OutputType.VIDEO)
        advanceUntilIdle()

        assertEquals("Mejor hasta 720p", dao.snapshot().single().qualityLabel)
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
        assertEquals("SoundReel", metadata.album)
        assertEquals(1_000L, metadata.durationMs)
        assertEquals("Song - Artist.m4a", metadata.fileName)
        assertEquals("Music/SoundReel/", metadata.folder)
        assertNull(metadata.trackNumber)
    }

    @Test
    fun `the chosen name pattern renames the published file`() = runTest {
        settings.update { it.copy(namePattern = NamePattern.INDEX_TITLE) }
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals("Song.m4a", publisher.publishedMetadata!!.fileName)
    }

    @Test
    fun `the chosen folder layout places the file below the artist`() = runTest {
        settings.update { it.copy(folderLayout = FolderLayout.ARTIST) }
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals("Music/SoundReel/Artist/", publisher.publishedMetadata!!.folder)
    }

    @Test
    fun `a link that is not a link is rejected before any work is scheduled`() = runTest {
        val repository = repository()

        val result = repository.start("not a link")

        assertEquals(StartDownload.Rejected("El enlace no parece válido"), result)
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

        assertEquals(StartDownload.Rejected("Ese enlace ya se está descargando"), second)
        assertEquals(1, dao.snapshot().size)

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `the row says it is finishing while the cover is inspected`() = runTest {
        val coverGate = CompletableDeferred<Unit>()
        cover.gate = coverGate
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        // The check opens the produced file, and that is part of finishing it.
        assertEquals(DownloadState.POST_PROCESSING, dao.snapshot().single().state)

        coverGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(DownloadState.COMPLETED, dao.snapshot().single().state)
    }

    @Test
    fun `attempts left active by a previous process are recovered as failed`() = runTest {
        dao.upsert(row("queued", DownloadState.QUEUED))
        dao.upsert(row("running", DownloadState.DOWNLOADING))
        val repository = repository()

        val recovered = repository.recoverInterrupted()

        assertEquals(2, recovered)
        val attempts = dao.snapshot()
        assertTrue(attempts.all { it.state == DownloadState.FAILED })
        assertTrue(attempts.all { it.errorMessage == "La app se cerró antes de terminar la descarga" })
    }

    @Test
    fun `a recovered attempt no longer blocks its link`() = runTest {
        dao.upsert(row("stuck", DownloadState.DOWNLOADING))
        val repository = repository()
        repository.recoverInterrupted()

        val result = repository.start("https://example.com/song")

        assertTrue(result is StartDownload.Started)
    }

    @Test
    fun `cancelling before the download starts records the cancellation`() = runTest {
        engine.gate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started

        repository.cancel(started.id)
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Cancelada", attempt.errorMessage)
        assertEquals(started.id, engine.cancelledProcess)
    }

    @Test
    fun `cancelling while the link is resolving records it and frees the link`() = runTest {
        engine.gate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()

        repository.cancel(started.id)
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Cancelada", attempt.errorMessage)
        assertTrue(repository.start("https://example.com/song") is StartDownload.Started)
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
    fun `a download that fails once is tried again and finishes`() = runTest {
        engine.downloadFailures.add(IllegalStateException("The connection dropped"))
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(DownloadState.COMPLETED, dao.snapshot().single().state)
        assertEquals(2, engine.downloadCount)
    }

    @Test
    fun `a download that fails twice is not tried a third time`() = runTest {
        engine.downloadFailures.add(IllegalStateException("The connection dropped"))
        engine.downloadFailures.add(IllegalStateException("The source is not available"))
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.FAILED, attempt.state)
        assertEquals("The source is not available", attempt.errorMessage)
        assertEquals(2, engine.downloadCount)
        assertNull(publisher.publishedFile)
    }

    @Test
    fun `a cancelled download is not tried again`() = runTest {
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started

        advanceUntilIdle()
        repository.cancel(started.id)
        advanceUntilIdle()

        assertEquals(1, engine.downloadCount)
        assertEquals(DownloadState.CANCELED, dao.snapshot().single().state)
    }

    @Test
    fun `a retried download leaves no staging copy behind`() = runTest {
        engine.downloadFailures.add(IllegalStateException("The connection dropped"))
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertTrue(root.listFiles().orEmpty().none { it.isDirectory })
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
        settings.setFormat(AudioFormat.M4A)
        settings.setQuality(AudioQuality.Q128)
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(
            DownloadOptions(
                format = AudioFormat.M4A,
                quality = AudioQuality.Q128,
                artistOverride = engine.resolved.artist,
            ),
            engine.requestedOptions,
        )
    }

    @Test
    fun `the subtitle language picked for the video travels with the attempt`() = runTest {
        val repository = repository()

        repository.start(
            "https://example.com/video",
            outputType = OutputType.VIDEO,
            subtitleLanguage = "es",
        )
        advanceUntilIdle()

        assertEquals("es", engine.requestedOptions?.subtitleLanguage)
    }

    @Test
    fun `an attempt without a subtitle picked asks for none`() = runTest {
        val repository = repository()

        repository.start("https://example.com/video", outputType = OutputType.VIDEO)
        advanceUntilIdle()

        assertNull(engine.requestedOptions?.subtitleLanguage)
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

    @Test
    fun `a preview reads the source without writing a row`() = runTest {
        val repository = repository()

        val resolved = repository.preview("https://example.com/song")

        assertEquals("Song", resolved?.title)
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun `a link the engine cannot be asked about is not read`() = runTest {
        val repository = repository()

        assertNull(repository.preview("example.com"))
    }

    @Test
    fun `a preview of a playlist lists it without writing a row`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First"), entry(2, "bbb", "Second")),
        )
        val repository = repository()

        val preview = repository.preview("https://www.youtube.com/playlist?list=PL123")

        assertEquals("Mixtape", preview?.title)
        assertEquals(2, (preview as ResolvedLink.Playlist).playlist.entries.size)
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun `a playlist link becomes one row per entry and publishes every song`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First"), entry(2, "bbb", "Second")),
        )
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        val rows = dao.snapshot()
        assertEquals(listOf("First", "Second"), rows.map { it.title })
        assertTrue(rows.all { it.state == DownloadState.COMPLETED })
        assertEquals(listOf(1, 2), publisher.published.map { it.trackNumber })
    }

    @Test
    fun `a playlist entry keeps its position in the file name`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First"), entry(2, "bbb", "Second")),
        )
        settings.update { it.copy(namePattern = NamePattern.INDEX_TITLE) }
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        assertEquals(
            listOf("01 - First.m4a", "02 - Second.m4a"),
            publisher.published.map { it.fileName },
        )
    }

    @Test
    fun `a playlist layout files the entries under the playlist name`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First")),
        )
        settings.update { it.copy(folderLayout = FolderLayout.PLAYLIST) }
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        assertEquals("Music/SoundReel/Mixtape/", publisher.published.single().folder)
    }

    @Test
    fun `a stream pinned in the preview is not forced on every playlist entry`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First")),
        )
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123", sourceStreamId = "251")
        advanceUntilIdle()

        assertNull(engine.requestedOptions?.sourceStreamId)
        assertEquals(1, publisher.published.single().trackNumber)
    }

    @Test
    fun `an entry that fails does not stop the rest of the playlist`() = runTest {
        engine.playlist = ResolvedPlaylist(
            title = "Mixtape",
            entries = listOf(entry(1, "aaa", "First"), entry(2, "bbb", "Second")),
        )
        engine.downloadErrors["https://www.youtube.com/watch?v=bbb"] =
            IllegalStateException("The source refused this one")
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        val rows = dao.snapshot()
        assertEquals(DownloadState.COMPLETED, rows.first { it.title == "First" }.state)
        assertEquals(DownloadState.FAILED, rows.first { it.title == "Second" }.state)
    }

    @Test
    fun `a playlist with nothing in it fails the waiting row`() = runTest {
        engine.playlist = ResolvedPlaylist(title = null, entries = emptyList())
        val repository = repository()

        repository.start("https://www.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        val row = dao.snapshot().single()
        assertEquals(DownloadState.FAILED, row.state)
        assertTrue(row.errorMessage.orEmpty().contains("nada para descargar"))
    }

    @Test
    fun `a file published as the user cancels is still recorded`() = runTest {
        dao.completeGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        // The attempt has already copied the file into the collection and is now recording it.
        advanceUntilIdle()
        assertNotNull(publisher.publishedFile)

        repository.cancel(started.id)
        advanceUntilIdle()
        dao.completeGate!!.complete(Unit)
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.COMPLETED, attempt.state)
        assertEquals("content://media/external/audio/media/1", attempt.destinationUri)
        assertNull("a completed row carries no cancellation reason", attempt.errorMessage)
    }

    @Test
    fun `the staging files are removed when the attempt is cancelled before it publishes`() = runTest {
        engine.downloadGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        val staging = File(root, stagingKey("https://example.com/song", OutputType.AUDIO))
        advanceUntilIdle()
        assertEquals(DownloadState.DOWNLOADING, dao.snapshot().single().state)
        assertTrue("the engine had written into the staging directory", staging.exists())

        repository.cancel(started.id)
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Cancelada", attempt.errorMessage)
        assertNull(attempt.destinationUri)
        assertNull(publisher.publishedFile)
        assertTrue("the staging directory survived the cancellation", !staging.exists())
    }

    @Test
    fun `the staging files are removed once the attempt is published`() = runTest {
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        val staging = File(root, stagingKey("https://example.com/song", OutputType.AUDIO))
        advanceUntilIdle()
        assertTrue(publisher.publishedFile != null)

        assertTrue("the staging directory survived the publish", !staging.exists())
    }

    @Test
    fun `the staging files are removed when the attempt fails`() = runTest {
        engine.downloadError = IllegalStateException("The source is not available")
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        val staging = File(root, stagingKey("https://example.com/song", OutputType.AUDIO))

        advanceUntilIdle()

        assertTrue("the staging directory survived the failure", !staging.exists())
    }

    @Test
    fun `the staging files are removed when the attempt is cancelled`() = runTest {
        dao.completeGate = CompletableDeferred()
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        val staging = File(root, stagingKey("https://example.com/song", OutputType.AUDIO))
        advanceUntilIdle()

        repository.cancel(started.id)
        advanceUntilIdle()
        dao.completeGate!!.complete(Unit)
        advanceUntilIdle()

        assertTrue("the staging directory survived the cancellation", !staging.exists())
    }

    @Test
    fun `a file that could not be published stays in app-private storage`() = runTest {
        publisher.error = IllegalStateException("The collection rejected the file")
        val repository = repository()
        val started = repository.start("https://example.com/song") as StartDownload.Started
        val staging = File(root, stagingKey("https://example.com/song", OutputType.AUDIO))

        advanceUntilIdle()

        // S7: a publication failure leaves the finished file in place, so this attempt is the one
        // outcome whose staging copy is not garbage.
        assertEquals(DownloadState.FAILED, dao.snapshot().single().state)
        assertTrue("S7 keeps the finished file", File(staging, "file.m4a").exists())
    }

    @Test
    fun `a song already in the collection asks before downloading it again`() = runTest {
        dao.upsert(
            row("old", DownloadState.COMPLETED).copy(
                sourceId = "source-1",
                title = "Song",
                artist = "Artist",
                destinationUri = "content://media/external/audio/media/7",
            ),
        )
        val repository = repository()

        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()

        val question = repository.observeDecisions().first { it.isNotEmpty() }.single()
        assertEquals(started.id, question.id)
        assertEquals("Song", question.title)
        assertNull("nothing was downloaded before the answer", engine.requestedOptions)
    }

    @Test
    fun `a different id with the same title and artist is the same song`() = runTest {
        dao.upsert(
            row("old", DownloadState.COMPLETED).copy(
                sourceId = "another-id",
                title = "Song",
                artist = "Artist",
            ),
        )
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertTrue(repository.observeDecisions().first { it.isNotEmpty() }.isNotEmpty())
    }

    @Test
    fun `a different song is not a duplicate`() = runTest {
        dao.upsert(
            row("old", DownloadState.COMPLETED).copy(
                sourceId = "another-id",
                title = "Another song",
                artist = "Artist",
            ),
        )
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(DownloadState.COMPLETED, dao.snapshot().first { it.id != "old" }.state)
        assertNotNull(engine.requestedOptions)
    }

    @Test
    fun `the skip policy records why it did not download`() = runTest {
        dao.upsert(row("old", DownloadState.COMPLETED).copy(sourceId = "source-1", title = "Song"))
        settings.update { it.copy(duplicatePolicy = com.musiclea.app.domain.engine.DuplicatePolicy.SKIP) }
        val repository = repository()

        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()

        val attempt = dao.snapshot().first { it.id == started.id }
        // The attempt was stopped on purpose by the policy the user set, so it did not fail.
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Esa canción ya está en tu colección", attempt.errorMessage)
        assertNull(engine.requestedOptions)
        assertTrue(repository.observeDecisions().first().isEmpty())
    }

    @Test
    fun `replacing removes the old file and its row before downloading`() = runTest {
        val oldUri = "content://media/external/audio/media/7"
        dao.upsert(
            row("old", DownloadState.COMPLETED).copy(
                sourceId = "source-1",
                title = "Song",
                destinationUri = oldUri,
            ),
        )
        val repository = repository()

        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        repository.resolveDuplicate(started.id, DuplicateResolution.REPLACE)
        advanceUntilIdle()

        assertEquals(listOf(oldUri), publisher.deletedUris)
        assertTrue(dao.snapshot().none { it.id == "old" })
        assertEquals(DownloadState.COMPLETED, dao.snapshot().single { it.id == started.id }.state)
    }

    @Test
    fun `keeping both downloads without touching the old copy`() = runTest {
        dao.upsert(
            row("old", DownloadState.COMPLETED).copy(
                sourceId = "source-1",
                title = "Song",
                destinationUri = "content://media/external/audio/media/7",
            ),
        )
        val repository = repository()

        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        repository.resolveDuplicate(started.id, DuplicateResolution.KEEP_BOTH)
        advanceUntilIdle()

        assertTrue(publisher.deletedUris.isEmpty())
        assertEquals(2, dao.snapshot().count { it.state == DownloadState.COMPLETED })
    }

    @Test
    fun `backing out of the question stops the attempt`() = runTest {
        dao.upsert(row("old", DownloadState.COMPLETED).copy(sourceId = "source-1", title = "Song"))
        val repository = repository()

        val started = repository.start("https://example.com/song") as StartDownload.Started
        advanceUntilIdle()
        repository.resolveDuplicate(started.id, DuplicateResolution.CANCEL)
        advanceUntilIdle()

        val attempt = dao.snapshot().first { it.id == started.id }
        assertEquals(DownloadState.CANCELED, attempt.state)
        assertEquals("Cancelada", attempt.errorMessage)
        assertNull(engine.requestedOptions)
    }

    @Test
    fun `the file name keeps what the source wrote unless cleaning was asked for`() = runTest {
        engine.resolved = ResolvedSource(
            sourceId = "source-1",
            title = "Song (Official Video)",
            artist = "Artist - Topic",
            durationMs = 1_000L,
            thumbnailUrl = null,
        )
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val metadata = publisher.publishedMetadata!!
        assertEquals("Song (Official Video)", metadata.title)
        assertEquals("Artist - Topic", metadata.artist)
    }

    @Test
    fun `cleaning the file name publishes the readable title and artist`() = runTest {
        engine.resolved = ResolvedSource(
            sourceId = "source-1",
            title = "Song (Official Video)",
            artist = "Artist - Topic",
            durationMs = 1_000L,
            thumbnailUrl = null,
        )
        settings.update { it.copy(cleanFileName = true) }
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val metadata = publisher.publishedMetadata!!
        assertEquals("Song", metadata.title)
        assertEquals("Artist", metadata.artist)
    }

    @Test
    fun `a finished file without the requested cover is saved with a warning`() = runTest {
        cover.hasCover = false
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.COMPLETED, attempt.state)
        assertEquals("Guardado sin carátula", attempt.warning)
        assertEquals(1, cover.inspected.size)
        assertEquals(attempt.warning, repository.observeDownloads().first().single().warning)
    }

    @Test
    fun `a finished file that carries the cover has nothing to warn about`() = runTest {
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertNull(dao.snapshot().single().warning)
        assertEquals(1, cover.inspected.size)
    }

    @Test
    fun `turning the cover off skips the check`() = runTest {
        settings.update { it.copy(embedCover = false) }
        cover.hasCover = false
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertTrue(cover.inspected.isEmpty())
        assertNull(dao.snapshot().single().warning)
    }

    @Test
    fun `a video download is recorded as a video`() = runTest {
        val repository = repository()

        repository.start("https://example.com/clip", null, OutputType.VIDEO, null)
        advanceUntilIdle()

        assertEquals(OutputType.VIDEO, dao.snapshot().single().outputType)
        assertEquals(
            OutputType.VIDEO,
            repository.observeDownloads().first().single().outputType,
        )
    }

    @Test
    fun `an audio download is recorded as an audio`() = runTest {
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals(OutputType.AUDIO, dao.snapshot().single().outputType)
    }

    @Test
    fun `the video of a song is not a second copy of the song`() = runTest {
        dao.upsert(
            row("download-audio", DownloadState.COMPLETED).copy(
                sourceId = "source-1",
                title = "Song",
                artist = "Artist",
                outputType = OutputType.AUDIO,
            ),
        )
        val repository = repository()

        repository.start("https://example.com/clip", null, OutputType.VIDEO, null)
        advanceUntilIdle()

        // The audio of the song is already in the collection, but a video is a different file.
        assertEquals(1, engine.downloadCount)
        assertEquals(DownloadState.COMPLETED, dao.snapshot().last().state)
    }

    @Test
    fun `the same video twice is a duplicate`() = runTest {
        dao.upsert(
            row("download-video", DownloadState.COMPLETED).copy(
                sourceId = "source-1",
                title = "Song",
                artist = "Artist",
                outputType = OutputType.VIDEO,
            ),
        )
        val repository = repository()

        repository.start("https://example.com/clip", null, OutputType.VIDEO, null)
        advanceUntilIdle()

        assertEquals(0, engine.downloadCount)
        assertTrue(repository.observeDecisions().first().isNotEmpty())
    }

    @Test
    fun `wifi only rejects downloads when not on unmetered network`() = runTest {
        settings.setWifiOnly(true)
        val repository = repository(networkPolicy = { false })

        val result = repository.start("https://example.com/song")

        assertTrue(result is StartDownload.Rejected)
        assertEquals(0, engine.downloadCount)
    }

    @Test
    fun `real album and track number from source are published`() = runTest {
        engine.resolved = ResolvedSource(
            sourceId = "s-1",
            title = "Track",
            artist = "Artist",
            durationMs = 120_000L,
            thumbnailUrl = null,
            album = "Real Album",
            trackNumber = 4,
        )
        val repository = repository()

        repository.start("https://example.com/song")
        advanceUntilIdle()

        assertEquals("Real Album", publisher.publishedMetadata?.album)
        assertEquals(4, publisher.publishedMetadata?.trackNumber)
    }

    @Test
    fun `retry, delete and clearFinished manage queue history`() = runTest {
        dao.upsert(row("failed-1", DownloadState.FAILED, "https://example.com/a"))
        dao.upsert(row("done-1", DownloadState.COMPLETED, "https://example.com/b"))
        dao.upsert(row("active-1", DownloadState.DOWNLOADING, "https://example.com/c"))
        val repository = repository()

        repository.delete("done-1")
        assertNull(dao.findById("done-1"))

        val retried = repository.retry("failed-1")
        advanceUntilIdle()
        assertTrue(retried is StartDownload.Started)

        repository.clearFinished()
        assertTrue(dao.snapshot().all { it.state in IN_FLIGHT_STATES })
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

    private fun entry(index: Int, id: String, title: String) = PlaylistEntry(
        index = index,
        sourceId = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = title,
        artist = "Artist",
        durationMs = 60_000L,
    )

    private fun TestScope.repository(
        networkPolicy: com.musiclea.app.domain.network.NetworkPolicy =
            com.musiclea.app.domain.network.NetworkPolicy { true },
    ): OfflineDownloadRepository {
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
            networkPolicy = networkPolicy,
        )
    }

    @Test
    fun `knownSource skips engine resolve and records metadata immediately`() = runTest {
        val repository = repository()
        val known = com.musiclea.app.domain.engine.ResolvedSource(
            sourceId = "vid-fast",
            title = "Tema Rápido",
            artist = "Artista",
            durationMs = 180_000L,
            thumbnailUrl = "https://example.com/thumb.jpg",
        )

        repository.start("https://music.youtube.com/watch?v=vid-fast", knownSource = known)
        advanceUntilIdle()

        assertEquals(0, engine.resolvedUrls.size)
        val attempt = dao.snapshot().single()
        assertEquals(DownloadState.COMPLETED, attempt.state)
        assertEquals("Tema Rápido", attempt.title)
        assertEquals("Artista", attempt.artist)
    }
}
