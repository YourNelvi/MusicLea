package com.musiclea.app.ui.home

import com.musiclea.app.data.download.FakeDownloadRepository
import com.musiclea.app.data.engine.FakeCookieStore
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.domain.engine.AudioStream
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadErrorCode
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val repository = FakeDownloadRepository()
    private val settings = FakeDownloadSettings()
    private val cookies = FakeCookieStore()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a settled link is read and its track is shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertEquals("Song", viewModel.uiState.value.preview?.title)
        assertEquals(1, repository.previewCount)
    }

    @Test
    fun `text that is not a link leaves no card`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange("a song I like")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.preview)
    }

    @Test
    fun `editing the link drops the old track before the new read finishes`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val firstRead = CompletableDeferred<Unit>()
        repository.previewGate = firstRead
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.preview)

        firstRead.complete(Unit)
        advanceUntilIdle()
        assertEquals("Song", viewModel.uiState.value.preview?.title)

        val secondRead = CompletableDeferred<Unit>()
        repository.previewGate = secondRead
        viewModel.onUrlChange("$LINK&t=10")

        assertNull(viewModel.uiState.value.preview)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.preview)
        assertEquals(2, repository.previewCount)

        secondRead.complete(Unit)
        advanceUntilIdle()
        assertEquals("Song", viewModel.uiState.value.preview?.title)
    }

    @Test
    fun `a read that fails leaves no card and no rejection`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = IllegalStateException("The source refused the read")
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.preview)
        assertNull(viewModel.uiState.value.rejection)
    }

    @Test
    fun `a read that needs a session says so and keeps the link usable`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = DownloadEngineException(
            DownloadErrorCode.AUTH_REQUIRED.message,
            code = DownloadErrorCode.AUTH_REQUIRED,
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.preview)
        assertEquals(DownloadErrorCode.AUTH_REQUIRED.message, viewModel.uiState.value.sessionNotice)
        assertEquals(LINK, viewModel.uiState.value.url)
        assertNull(viewModel.uiState.value.rejection)
    }

    @Test
    fun `a read that fails for another reason says nothing`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = DownloadEngineException(
            DownloadErrorCode.EXTRACTION_FAILED.message,
            code = DownloadErrorCode.EXTRACTION_FAILED,
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.sessionNotice)
    }

    @Test
    fun `starting the download hands the card over to the running download`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        assertEquals("Song", viewModel.uiState.value.preview?.title)

        viewModel.onDownload()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.preview)
        assertEquals("", viewModel.uiState.value.url)
    }

    @Test
    fun `a rejected link keeps the rejection and the card`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.startResult = StartDownload.Rejected("That link is already downloading")
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onDownload()
        advanceUntilIdle()

        assertEquals("That link is already downloading", viewModel.uiState.value.rejection)
        assertEquals("Song", viewModel.uiState.value.preview?.title)
        assertEquals(LINK, viewModel.uiState.value.url)
    }

    @Test
    fun `a slow read says it is reading before the card arrives`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        val gate = CompletableDeferred<Unit>()
        repository.previewGate = gate

        viewModel.onUrlChange(LINK)
        advanceTimeBy(1_700)

        assertTrue(viewModel.uiState.value.previewReading)
        assertNull(viewModel.uiState.value.preview)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.previewReading)
        assertEquals("Song", viewModel.uiState.value.preview?.title)
    }

    @Test
    fun `a stale read touches nothing the newer one owns`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        repository.blockingPreviewGates.addLast(first)
        repository.blockingPreviewGates.addLast(second)
        repository.previewSources.addLast(sourceNamed("Stale"))
        repository.previewSources.addLast(sourceNamed("Fresh"))

        viewModel.onUrlChange(LINK)
        advanceTimeBy(1_700)
        assertTrue(viewModel.uiState.value.previewReading)

        viewModel.onUrlChange(LINK_TWO)
        assertFalse("the line survived the link change", viewModel.uiState.value.previewReading)
        advanceTimeBy(1_700)
        assertTrue("the newer read never showed its hint", viewModel.uiState.value.previewReading)

        // The abandoned read answers now, long after the newer one started showing its hint.
        first.complete(Unit)
        advanceUntilIdle()

        assertTrue("the stale read hid the newer hint", viewModel.uiState.value.previewReading)
        assertNull(
            "the stale read published its card under the new link",
            viewModel.uiState.value.preview,
        )

        second.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.previewReading)
        assertEquals("Fresh", viewModel.uiState.value.preview?.title)
    }

    @Test
    fun `a read that answers before the hint never shows it`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        val states = observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.previewReading)
        assertFalse("the hint flashed for a fast read", states.any { it.previewReading })
        assertEquals("Song", viewModel.uiState.value.preview?.title)
    }

    @Test
    fun `a stream pinned in the preview is what the download asks for`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = ResolvedSource(
            sourceId = "source-1",
            title = "Song",
            artist = "Artist",
            durationMs = 222_000L,
            thumbnailUrl = null,
            audioStreams = listOf(AudioStream("251", "opus", 142)),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onStreamChange("251")
        viewModel.onDownload()
        advanceUntilIdle()

        assertEquals("251", repository.requestedStreamId)
    }

    @Test
    fun `editing the link drops the stream pinned for the old one`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onStreamChange("251")
        viewModel.onUrlChange(LINK_TWO)

        assertNull(viewModel.uiState.value.chosenStreamId)
    }

    @Test
    fun `a duplicate question walks through both steps and is answered once`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        repository.askAbout("download-1", "Song")
        advanceUntilIdle()

        assertEquals("Song", viewModel.uiState.value.duplicate?.title)
        assertEquals(DuplicateStep.CONFIRM, viewModel.uiState.value.duplicateStep)

        viewModel.onDuplicateConfirmed()
        assertEquals(DuplicateStep.CHOOSE, viewModel.uiState.value.duplicateStep)

        viewModel.onDuplicateAction(DuplicateResolution.REPLACE)
        advanceUntilIdle()

        assertEquals(
            listOf("download-1" to DuplicateResolution.REPLACE),
            repository.resolvedDuplicates,
        )
        assertNull(viewModel.uiState.value.duplicate)
        assertEquals(DuplicateStep.CONFIRM, viewModel.uiState.value.duplicateStep)
    }

    @Test
    fun `closing the duplicate question stops the attempt`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        repository.askAbout("download-1", "Song")
        advanceUntilIdle()

        viewModel.onDuplicateDismissed()
        advanceUntilIdle()

        assertEquals(
            listOf("download-1" to DuplicateResolution.CANCEL),
            repository.resolvedDuplicates,
        )
    }

    @Test
    fun `the video mode offers the qualities the engine reported under the ceiling`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("1080p", "720p", "480p"), state.videoQualities.map { it.label })
        assertEquals("1080p", state.selectedVideoQuality?.label)
    }

    @Test
    fun `the ceiling in the settings decides the qualities on offer`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        settings.update { it.copy(resolutionCap = ResolutionCap.P720) }
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertEquals(
            listOf("720p", "480p"),
            viewModel.uiState.value.videoQualities.map { it.label },
        )
    }

    @Test
    fun `a video download asks for the quality the user picked`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onVideoQualityChange(viewModel.uiState.value.videoQualities[1])
        viewModel.onDownload()
        advanceUntilIdle()

        assertEquals(OutputType.VIDEO, repository.requestedOutputType)
        assertEquals("136", repository.requestedVideoQuality?.formatId)
        assertEquals(720, repository.requestedVideoQuality?.height)
    }

    @Test
    fun `an audio download stays audio and pins no quality`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onDownload()
        advanceUntilIdle()

        assertEquals(OutputType.AUDIO, repository.requestedOutputType)
        assertNull(repository.requestedVideoQuality)
        assertEquals("", viewModel.uiState.value.url)
    }

    @Test
    fun `video mode can download audio instead and clears the link`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onDownloadAudio()
        advanceUntilIdle()

        assertEquals(OutputType.AUDIO, repository.requestedOutputType)
        assertNull(repository.requestedVideoQuality)
        assertEquals("", viewModel.uiState.value.url)
    }

    @Test
    fun `the mode belongs to the screen and not to the field`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onModeChange(HomeMode.VIDEO)

        assertEquals(HomeMode.VIDEO, viewModel.uiState.value.mode)
    }

    @Test
    fun `editing the link drops the quality pinned for the old one`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onVideoQualityChange(viewModel.uiState.value.videoQualities[1])

        viewModel.onUrlChange(LINK_TWO)

        assertNull(viewModel.uiState.value.selectedVideoQuality)
    }

    @Test
    fun `a link that needs a session names the service to import cookies for`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        assertEquals(CookieStoreId.INSTAGRAM, viewModel.uiState.value.sessionService)
        assertEquals(DownloadErrorCode.AUTH_REQUIRED.message, viewModel.uiState.value.sessionNotice)
    }

    @Test
    fun `a read that fails for another reason names no service`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = DownloadEngineException(
            DownloadErrorCode.EXTRACTION_FAILED.message,
            code = DownloadErrorCode.EXTRACTION_FAILED,
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.sessionService)
    }

    @Test
    fun `a link on an unknown service names no service`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange("https://example.com/clip")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.sessionService)
    }

    @Test
    fun `importing cookies from the notice stores them for the link's service and reads it again`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()
        assertEquals(1, repository.previewCount)

        // The platform accepts the jar the user just picked, so the next read answers.
        repository.previewError = null
        viewModel.onImportCookies("jar")
        advanceUntilIdle()

        assertEquals(CookieStoreId.INSTAGRAM, cookies.lastImportId)
        assertEquals(1, cookies.importCount)
        assertEquals(2, repository.previewCount)
        assertEquals("Song", viewModel.uiState.value.preview?.title)
        assertNull(viewModel.uiState.value.sessionNotice)
        assertNull(viewModel.uiState.value.sessionService)
    }

    @Test
    fun `a rejected jar says why and keeps the service on offer`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        cookies.importResult = CookieImport.NotNetscape
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        viewModel.onImportCookies("nothing")
        advanceUntilIdle()

        assertEquals("Ese archivo no es un cookies.txt en formato Netscape", viewModel.uiState.value.sessionNotice)
        assertEquals(CookieStoreId.INSTAGRAM, viewModel.uiState.value.sessionService)
        assertEquals(1, repository.previewCount)
    }

    @Test
    fun `an unreadable jar says so without touching the store`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        viewModel.onImportCookies(null)
        advanceUntilIdle()

        assertEquals("No se pudo leer el archivo", viewModel.uiState.value.sessionNotice)
        assertEquals(0, cookies.importCount)
    }

    @Test
    fun `editing the link drops the service named by the old notice`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        viewModel.onUrlChange(LINK)

        assertNull(viewModel.uiState.value.sessionService)
        assertNull(viewModel.uiState.value.sessionNotice)
    }

    @Test
    fun `the video section lists the subtitles the link has`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("en", "English", listOf("vtt"), automatic = false),
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = true),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onListSubtitles()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("en", "es"), state.subtitles.map { it.language })
        assertTrue(state.subtitlesListed)
        assertFalse(state.subtitlesLoading)
        assertNull(state.selectedSubtitleLanguage)
    }

    @Test
    fun `a link without subtitles reports that it has none`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onListSubtitles()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.subtitlesListed)
        assertTrue(state.subtitles.isEmpty())
        assertNull(state.selectedSubtitleLanguage)
    }

    @Test
    fun `a video download asks for the subtitle language the user picked`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("en", "English", listOf("vtt"), automatic = false),
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onListSubtitles()
        advanceUntilIdle()

        viewModel.onSubtitleChange("es")
        viewModel.onDownload()
        advanceUntilIdle()

        assertEquals("es", repository.requestedSubtitleLanguage)
    }

    @Test
    fun `a video download without a subtitle picked asks for none`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onListSubtitles()
        advanceUntilIdle()

        viewModel.onDownload()
        advanceUntilIdle()

        assertNull(repository.requestedSubtitleLanguage)
    }

    @Test
    fun `an audio download asks for no subtitles even after one was listed`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onListSubtitles()
        advanceUntilIdle()
        viewModel.onSubtitleChange("es")

        viewModel.onDownloadAudio()
        advanceUntilIdle()

        assertEquals(OutputType.AUDIO, repository.requestedOutputType)
        assertNull(repository.requestedSubtitleLanguage)
    }

    @Test
    fun `editing the link drops the subtitles listed for the old one`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onListSubtitles()
        advanceUntilIdle()
        viewModel.onSubtitleChange("es")

        viewModel.onUrlChange(LINK_TWO)

        val state = viewModel.uiState.value
        assertTrue(state.subtitles.isEmpty())
        assertFalse(state.subtitlesListed)
        assertNull(state.selectedSubtitleLanguage)
    }

    @Test
    fun `with the subtitles setting off the link is not asked for any`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        settings.update { it.copy(downloadSubtitles = false) }
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        viewModel.onListSubtitles()
        advanceUntilIdle()

        assertEquals(0, repository.subtitleCount)
        assertTrue(viewModel.uiState.value.subtitles.isEmpty())
        assertFalse(viewModel.uiState.value.subtitlesListed)
    }

    @Test
    fun `with the subtitles setting off a picked language is not carried`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        repository.subtitles = listOf(
            SubtitleTrack("es", "Spanish", listOf("vtt"), automatic = false),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)
        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        viewModel.onListSubtitles()
        advanceUntilIdle()
        viewModel.onSubtitleChange("es")
        settings.update { it.copy(downloadSubtitles = false) }

        viewModel.onDownload()
        advanceUntilIdle()

        assertNull(repository.requestedSubtitleLanguage)
    }

    @Test
    fun `skipping a session request leaves public links usable for analysis and download`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.previewError = authRequired()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(INSTAGRAM_LINK)
        advanceUntilIdle()

        assertEquals(DownloadErrorCode.AUTH_REQUIRED.message, viewModel.uiState.value.sessionNotice)
        assertEquals(CookieStoreId.INSTAGRAM, viewModel.uiState.value.sessionService)

        // User ignores/cancels authentication and pastes a public link instead.
        repository.previewError = null
        repository.source = sourceNamed("Public Song")
        viewModel.onUrlChange(LINK)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.sessionNotice)
        assertNull(viewModel.uiState.value.sessionService)
        assertEquals("Public Song", viewModel.uiState.value.preview?.title)

        viewModel.onDownload()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.preview)
        assertNull(viewModel.uiState.value.rejection)
    }

    @Test
    fun `audio and video sections only show downloads of their own kind`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val pinterestVideo = Download(
            id = "video-1",
            sourceUrl = "https://www.pinterest.com/pin/664281013778109217/",
            sourceId = "664281013778109217",
            title = "Pinterest Video",
            artist = "Creator",
            durationMs = 15_000L,
            thumbnailUrl = null,
            state = DownloadState.COMPLETED,
            bytesWritten = 7_800_000L,
            destinationUri = "content://media/external/video/media/1",
            errorMessage = null,
            outputType = OutputType.VIDEO,
            createdAt = 200L,
        )
        val song = Download(
            id = "audio-1",
            sourceUrl = LINK,
            sourceId = "jNQXAC9IVRw",
            title = "Me at the zoo",
            artist = "jawed",
            durationMs = 19_000L,
            thumbnailUrl = null,
            state = DownloadState.COMPLETED,
            bytesWritten = 250_000L,
            destinationUri = "content://media/external/audio/media/1",
            errorMessage = null,
            outputType = OutputType.AUDIO,
            createdAt = 100L,
        )
        repository.publish(listOf(pinterestVideo))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        assertEquals(HomeMode.AUDIO, viewModel.uiState.value.mode)
        assertNull(viewModel.uiState.value.current)

        viewModel.onModeChange(HomeMode.VIDEO)
        assertEquals("video-1", viewModel.uiState.value.current?.id)

        repository.publish(listOf(pinterestVideo, song))
        assertEquals("video-1", viewModel.uiState.value.current?.id)

        viewModel.onModeChange(HomeMode.AUDIO)
        assertEquals("audio-1", viewModel.uiState.value.current?.id)
    }

    @Test
    fun `a resolved playlist opens the picker and can download only selected tracks`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.playlist = ResolvedPlaylist(
            title = "Road Trip",
            entries = listOf(
                PlaylistEntry(1, "id-1", "https://youtu.be/id-1", "Track One", "Artist A", 180_000L),
                PlaylistEntry(2, "id-2", "https://youtu.be/id-2", "Track Two", "Artist B", 200_000L),
                PlaylistEntry(3, "id-3", "https://youtu.be/id-3", "Track Three", "Artist C", 210_000L),
            ),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange("https://music.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        assertEquals("Road Trip", viewModel.uiState.value.playlistPicker?.title)
        assertEquals(setOf("id-1", "id-2", "id-3"), viewModel.uiState.value.selectedPlaylistEntryIds)

        viewModel.onTogglePlaylistEntry("id-2")
        assertEquals(setOf("id-1", "id-3"), viewModel.uiState.value.selectedPlaylistEntryIds)

        viewModel.onDownloadSelectedPlaylistEntries()
        advanceUntilIdle()

        assertEquals(setOf("id-1", "id-3"), repository.requestedPlaylistEntryIds)
        assertNull(viewModel.uiState.value.playlistPicker)
        assertEquals("", viewModel.uiState.value.url)
    }

    @Test
    fun `a resolved playlist can download all tracks directly`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.playlist = ResolvedPlaylist(
            title = "Road Trip",
            entries = listOf(
                PlaylistEntry(1, "id-1", "https://youtu.be/id-1", "Track One", "Artist A", 180_000L),
                PlaylistEntry(2, "id-2", "https://youtu.be/id-2", "Track Two", "Artist B", 200_000L),
            ),
        )
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange("https://music.youtube.com/playlist?list=PL123")
        advanceUntilIdle()

        viewModel.onTogglePlaylistEntry("id-2")
        viewModel.onDownloadAllPlaylistEntries()
        advanceUntilIdle()

        assertNull(repository.requestedPlaylistEntryIds)
        assertNull(viewModel.uiState.value.playlistPicker)
        assertEquals("", viewModel.uiState.value.url)
    }

    @Test
    fun `music and search tabs keep their pasted links completely separate`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        assertEquals(LINK, viewModel.uiState.value.url)

        viewModel.onModeChange(HomeMode.VIDEO)
        assertEquals("", viewModel.uiState.value.url)

        viewModel.onUrlChange(LINK_TWO)
        assertEquals(LINK_TWO, viewModel.uiState.value.url)

        viewModel.onModeChange(HomeMode.AUDIO)
        assertEquals(LINK, viewModel.uiState.value.url)
    }

    @Test
    fun `resolving a link in search mode opens the pre-download config sheet`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.source = sourceWithVideo()
        val viewModel = HomeViewModel(repository, settings, cookies)
        observe(viewModel)

        viewModel.onUrlChange(LINK)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.searchConfigSheet.visible)

        viewModel.onModeChange(HomeMode.VIDEO)
        viewModel.onUrlChange(LINK_TWO)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.searchConfigSheet.visible)

        viewModel.onSearchDownloadTypeChange(HomeMode.AUDIO)
        viewModel.onStartConfiguredSearchDownload()
        advanceUntilIdle()

        assertEquals(OutputType.AUDIO, repository.requestedOutputType)
        assertFalse(viewModel.uiState.value.searchConfigSheet.visible)
        assertEquals("", viewModel.uiState.value.url)
    }

    private fun authRequired() = DownloadEngineException(
        DownloadErrorCode.AUTH_REQUIRED.message,
        code = DownloadErrorCode.AUTH_REQUIRED,
    )

    /** The state only flows while something watches it, so reading it once is not enough. */
    private fun TestScope.observe(viewModel: HomeViewModel): List<HomeUiState> {
        val states = mutableListOf<HomeUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states.add(it) }
        }
        return states
    }

    private fun sourceNamed(title: String) = ResolvedSource(
        sourceId = title.lowercase(),
        title = title,
        artist = "Artist",
        durationMs = 222_000L,
        thumbnailUrl = null,
    )

    /** A link that carries an image track in several resolutions, one above the ceiling. */
    private fun sourceWithVideo() = ResolvedSource(
        sourceId = "source-1",
        title = "Clip",
        artist = "Artist",
        durationMs = 222_000L,
        thumbnailUrl = null,
        videoQualities = listOf(
            VideoQuality("137", 1080, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
            VideoQuality("136", 720, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
            VideoQuality("135", 480, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
            VideoQuality("313", 2160, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
        ),
    )

    private companion object {
        const val LINK = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
        const val LINK_TWO = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
        const val INSTAGRAM_LINK = "https://www.instagram.com/p/abc/"
    }
}
