package com.musiclea.app.ui.lyrics

import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.lyrics.EmbedOutcome
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.lyrics.LyricsResult
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.domain.repository.LibraryRepository
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `manual search opens sheet with lyrics without track uri`() = runTest {
        val viewModel = LyricsViewModel(
            repository = FakeLibraryRepository(),
            lyricsProvider = FakeLyricsProvider(
                LyricsResult(
                    trackName = "Midnight City",
                    artistName = "M83",
                    syncedLyrics = "[00:10.00] Waiting in a car",
                    plainLyrics = "Waiting in a car",
                ),
            ),
            lyricsEmbedder = FakeLyricsEmbedder(),
            settings = FakeSettings(),
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.onManualTitleChanged("Midnight City")
        viewModel.onManualArtistChanged("M83")
        viewModel.onSearchManual()
        advanceUntilIdle()

        val sheet = viewModel.uiState.value.activeSheet
        assertNotNull(sheet)
        assertNull(sheet?.trackUri)
        assertEquals("[00:10.00] Waiting in a car", sheet?.displayedLyrics)

        viewModel.onSelectMode(LyricsMode.PLAIN)
        advanceUntilIdle()
        assertEquals("Waiting in a car", viewModel.uiState.value.activeSheet?.displayedLyrics)
        collector.cancel()
    }

    @Test
    fun `device track permission refreshes tracks and filters by query`() = runTest {
        val repo = FakeLibraryRepository(
            scanned = listOf(
                Track(1L, "Teardrop", "Massive Attack", "Mezzanine", 329_000L, "content://audio/1"),
                Track(2L, "Intro", "The xx", "xx", 127_000L, "content://audio/2"),
            ),
        )
        val viewModel = LyricsViewModel(
            repository = repo,
            lyricsProvider = FakeLyricsProvider(null),
            lyricsEmbedder = FakeLyricsEmbedder(),
            settings = FakeSettings(),
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.onPermissionChanged(true)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.tracks.size)

        viewModel.onFilterQueryChanged("Massive")
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.visibleTracks.size)
        assertEquals("Teardrop", viewModel.uiState.value.visibleTracks.single().title)
        collector.cancel()
    }

    @Test
    fun `write permission request retries embedding when granted`() = runTest {
        val embedder = FakeLyricsEmbedder(
            outcomes = ArrayDeque(listOf(EmbedOutcome.NeedsWritePermission, EmbedOutcome.Success)),
        )
        val viewModel = LyricsViewModel(
            repository = FakeLibraryRepository(),
            lyricsProvider = FakeLyricsProvider(
                LyricsResult("Song", "Artist", "[00:01.00] Hello", "Hello"),
            ),
            lyricsEmbedder = embedder,
            settings = FakeSettings(),
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.onTrackSelected(Track(1L, "Song", "Artist", "Album", 120_000L, "content://audio/1"))
        advanceUntilIdle()

        viewModel.onEmbedLyrics()
        advanceUntilIdle()
        assertEquals("content://audio/1", viewModel.uiState.value.activeSheet?.needsWritePermissionUri)

        viewModel.onWritePermissionResult(true)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.activeSheet?.needsWritePermissionUri)
        assertEquals("Letra incrustada en el archivo.", viewModel.uiState.value.activeSheet?.embedMessage)
        assertEquals(2, embedder.calls)
        collector.cancel()
    }

    @Test
    fun `folders and sort filters organize device tracks`() = runTest {
        val repo = FakeLibraryRepository(
            scanned = listOf(
                Track(1L, "Alpha", "Zed", "A", 100_000L, "content://1", sizeBytes = 2_000_000L, dateAddedMs = 100L, dateModifiedMs = 500L, folder = "Music/Pop"),
                Track(2L, "Beta", "Amy", "B", 100_000L, "content://2", sizeBytes = 5_000_000L, dateAddedMs = 300L, dateModifiedMs = 300L, folder = "Download"),
                Track(3L, "Gamma", "Ben", "C", 100_000L, "content://3", sizeBytes = 1_000_000L, dateAddedMs = 200L, dateModifiedMs = 200L, folder = "Music/Pop"),
            ),
        )
        val viewModel = LyricsViewModel(
            repository = repo,
            lyricsProvider = FakeLyricsProvider(null),
            lyricsEmbedder = FakeLyricsEmbedder(),
            settings = FakeSettings(),
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.onPermissionChanged(true)
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.folders.size)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), viewModel.uiState.value.visibleTracks.map { it.title })

        viewModel.onSortChange(LyricsSort.ARTIST)
        advanceUntilIdle()
        assertEquals(listOf("Beta", "Gamma", "Alpha"), viewModel.uiState.value.visibleTracks.map { it.title })

        viewModel.onSortChange(LyricsSort.SIZE)
        advanceUntilIdle()
        assertEquals(listOf("Beta", "Alpha", "Gamma"), viewModel.uiState.value.visibleTracks.map { it.title })

        viewModel.onSelectFolder("Music/Pop")
        advanceUntilIdle()
        assertEquals(listOf("Alpha", "Gamma"), viewModel.uiState.value.visibleTracks.map { it.title })

        collector.cancel()
    }

    @Test
    fun `multiple lyrics candidates can be switched by duration and mode`() = runTest {
        val v1 = LyricsResult("Song", "Artist", "[00:01.00] V1", "V1", id = 1L, albumName = "Studio", durationSec = 200L)
        val v2 = LyricsResult("Song", "Artist", null, "V2 Live", id = 2L, albumName = "Live", durationSec = 245L)
        val viewModel = LyricsViewModel(
            repository = FakeLibraryRepository(),
            lyricsProvider = FakeMultiLyricsProvider(listOf(v1, v2)),
            lyricsEmbedder = FakeLyricsEmbedder(),
            settings = FakeSettings(),
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.onManualTitleChanged("Song")
        viewModel.onSearchManual()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.activeSheet?.candidates?.size)
        assertEquals("[00:01.00] V1", viewModel.uiState.value.activeSheet?.displayedLyrics)

        viewModel.onSelectCandidate(1)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.activeSheet?.selectedCandidateIndex)
        assertEquals("V2 Live", viewModel.uiState.value.activeSheet?.displayedLyrics)

        collector.cancel()
    }

    private class FakeLibraryRepository(
        private val scanned: List<Track> = emptyList(),
    ) : LibraryRepository {
        private val tracks = MutableStateFlow<List<Track>>(emptyList())
        private val videos = MutableStateFlow<List<Video>>(emptyList())

        override fun observeTracks(): Flow<List<Track>> = tracks
        override fun observeVideos(): Flow<List<Video>> = videos
        override suspend fun refresh(audio: Boolean, video: Boolean) {
            if (audio) tracks.value = scanned
        }

        override suspend fun removeTrack(id: Long) = Unit
        override suspend fun removeVideo(id: Long) = Unit
    }

    private class FakeLyricsProvider(
        private val result: LyricsResult?,
    ) : LyricsProvider {
        override suspend fun fetchLyrics(title: String, artist: String?, durationMs: Long): LyricsResult? = result
    }

    private class FakeMultiLyricsProvider(
        private val candidates: List<LyricsResult>,
    ) : LyricsProvider {
        override suspend fun fetchLyrics(title: String, artist: String?, durationMs: Long): LyricsResult? =
            candidates.firstOrNull()

        override suspend fun searchLyricsCandidates(
            title: String,
            artist: String?,
            durationMs: Long,
        ): List<LyricsResult> = candidates
    }

    private class FakeLyricsEmbedder(
        private val outcomes: ArrayDeque<EmbedOutcome> = ArrayDeque(listOf(EmbedOutcome.Success)),
    ) : LyricsEmbedder {
        var calls = 0
        override suspend fun embedInFile(file: File, lyrics: String): Boolean = true
        override suspend fun embedInContentUri(contentUri: String, fileExtensionHint: String, lyrics: String): Boolean = true
        override suspend fun embedInContentUriWithOutcome(
            contentUri: String,
            fileExtensionHint: String,
            lyrics: String,
        ): EmbedOutcome {
            calls++
            return if (outcomes.isNotEmpty()) outcomes.removeFirst() else EmbedOutcome.Success
        }
    }

    private class FakeSettings : DownloadSettings {
        private val flow = MutableStateFlow(DownloadOptions())
        override val options: Flow<DownloadOptions> = flow
        override fun current(): DownloadOptions = flow.value
        override fun update(transform: (DownloadOptions) -> DownloadOptions) {
            flow.value = transform(flow.value)
        }
    }
}
