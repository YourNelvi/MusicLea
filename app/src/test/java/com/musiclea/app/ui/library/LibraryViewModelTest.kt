package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `granting permission scans once even when the callback repeats`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository()
        val viewModel = LibraryViewModel(repository)

        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = false)
        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = false)

        assertEquals(1, repository.refreshCount)
        assertEquals(listOf(true to false), repository.refreshes)
    }

    @Test
    fun `denying permission does not scan`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository()
        val viewModel = LibraryViewModel(repository)

        viewModel.onPermissionsChanged(audioGranted = false, videoGranted = false)

        val state = viewModel.uiState.first { it.permission == LibraryPermissionState.Denied }
        assertEquals(0, repository.refreshCount)
        assertEquals(LibraryPermissionState.Denied, state.permission)
    }

    @Test
    fun `granting the video permission later scans the videos too`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository()
        val viewModel = LibraryViewModel(repository)
        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = false)

        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = true)

        // Each collection is read on its own, so the video read arrives as its own call.
        assertEquals(listOf(true to false, true to false, false to true), repository.refreshes)
        val state = viewModel.uiState.first { it.videoPermission == LibraryPermissionState.Granted }
        assertEquals(LibraryPermissionState.Granted, state.videoPermission)
    }

    @Test
    fun `a failed scan is reported and clears the scanning flag`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            audioFailure = IllegalStateException("unreadable"),
            videoFailure = IllegalStateException("unreadable"),
        )
        val viewModel = LibraryViewModel(repository)

        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = true)

        val state = viewModel.uiState.first { it.hasScanned }
        assertTrue(state.audioScanFailed)
        assertTrue(state.videoScanFailed)
        assertFalse(state.isScanning)
    }

    @Test
    fun `a failed video scan leaves the audio section untouched`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(videoFailure = IllegalStateException("unreadable"))
        val viewModel = LibraryViewModel(repository)

        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = true)

        val state = viewModel.uiState.first { it.hasScanned }
        assertFalse(state.audioScanFailed)
        assertTrue(state.videoScanFailed)
    }

    @Test
    fun `a later scan clears the previous failure`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            audioFailure = IllegalStateException("unreadable"),
            videoFailure = IllegalStateException("unreadable"),
        )
        val viewModel = LibraryViewModel(repository)
        viewModel.onPermissionsChanged(audioGranted = true, videoGranted = true)
        assertTrue(viewModel.uiState.first { it.hasScanned }.audioScanFailed)

        repository.audioFailure = null
        repository.videoFailure = null
        viewModel.refresh()

        val state = viewModel.uiState.first { it.hasScanned && !it.audioScanFailed }
        assertFalse(state.audioScanFailed)
        assertFalse(state.videoScanFailed)
    }

    @Test
    fun `the library opens on the audio section`() = runTest(dispatcher.scheduler) {
        val viewModel = LibraryViewModel(FakeLibraryRepository())

        assertEquals(LibraryMedium.AUDIO, viewModel.uiState.first().medium)
    }

    @Test
    fun `the video section can be chosen`() = runTest(dispatcher.scheduler) {
        val viewModel = LibraryViewModel(FakeLibraryRepository())

        viewModel.onMediumChange(LibraryMedium.VIDEO)

        assertEquals(LibraryMedium.VIDEO, viewModel.uiState.first { it.medium == LibraryMedium.VIDEO }.medium)
    }

    @Test
    fun `the audio empty state only exists after a clean scan`() {
        assertFalse(LibraryUiState().audioEmpty)
        assertTrue(LibraryUiState(hasScanned = true).audioEmpty)
        assertFalse(LibraryUiState(hasScanned = true, isScanning = true).audioEmpty)
        assertFalse(LibraryUiState(hasScanned = true, audioScanFailed = true).audioEmpty)
        assertFalse(LibraryUiState(hasScanned = true, tracks = listOf(sampleTrack)).audioEmpty)
    }

    @Test
    fun `the video empty state only exists after a clean scan with the video permission`() {
        val granted = LibraryUiState(
            hasScanned = true,
            videoPermission = LibraryPermissionState.Granted,
        )

        assertTrue(granted.videoEmpty)
        assertFalse(LibraryUiState(hasScanned = true).videoEmpty)
        assertFalse(granted.copy(isScanning = true).videoEmpty)
        assertFalse(granted.copy(videoScanFailed = true).videoEmpty)
        assertFalse(granted.copy(videos = listOf(sampleVideo)).videoEmpty)
    }

    @Test
    fun `the library opens on the name order with an empty query`() = runTest(dispatcher.scheduler) {
        val state = LibraryViewModel(FakeLibraryRepository()).uiState.first()

        assertEquals("", state.query)
        assertEquals(LibrarySort.NAME, state.sort)
    }

    @Test
    fun `typing a query narrows the section on screen`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            tracks = listOf(
                sampleTrack.copy(id = 1L, title = "Midnight City"),
                sampleTrack.copy(id = 2L, title = "Teardrop"),
            ),
        )
        val viewModel = LibraryViewModel(repository)

        viewModel.onQueryChange("tear")

        val state = viewModel.uiState.first { it.query == "tear" }
        assertEquals(listOf(2L), state.visibleTracks.map { it.id })
    }

    @Test
    fun `choosing an order rearranges the items`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            tracks = listOf(
                sampleTrack.copy(id = 1L, title = "Alpha", sizeBytes = 10L),
                sampleTrack.copy(id = 2L, title = "Beta", sizeBytes = 90L),
            ),
        )
        val viewModel = LibraryViewModel(repository)

        viewModel.onSortChange(LibrarySort.SIZE)

        val state = viewModel.uiState.first { it.sort == LibrarySort.SIZE }
        assertEquals(listOf(2L, 1L), state.visibleTracks.map { it.id })
    }

    @Test
    fun `the videos are searched and ordered with the same controls`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            videos = listOf(
                sampleVideo.copy(id = 1L, title = "Beta", sizeBytes = 10L),
                sampleVideo.copy(id = 2L, title = "Alpha", sizeBytes = 90L),
            ),
        )
        val viewModel = LibraryViewModel(repository)
        viewModel.onMediumChange(LibraryMedium.VIDEO)

        viewModel.onSortChange(LibrarySort.SIZE)

        val state = viewModel.uiState.first { it.sort == LibrarySort.SIZE }
        assertEquals(listOf(2L, 1L), state.visibleVideos.map { it.id })
    }

    @Test
    fun `no matches is only reported when the section has items and the query hides them all`() {
        val state = LibraryUiState(
            tracks = listOf(sampleTrack),
            videos = listOf(sampleVideo),
        )

        assertTrue(state.copy(query = "zzz").audioNoMatches)
        assertTrue(state.copy(query = "zzz").videoNoMatches)
        assertFalse(state.copy(query = "zzz").copy(tracks = emptyList()).audioNoMatches)
        assertFalse(state.copy(query = "   ").audioNoMatches)
        assertFalse(state.copy(query = "title").audioNoMatches)
    }

    @Test
    fun `a deleted track leaves the list`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            tracks = listOf(
                sampleTrack.copy(id = 1L, title = "Kept"),
                sampleTrack.copy(id = 2L, title = "Gone"),
            ),
            videos = listOf(sampleVideo),
        )
        val viewModel = LibraryViewModel(repository)

        viewModel.onDeleted(LibraryMedium.AUDIO, 2L)

        val state = viewModel.uiState.first { it.tracks.size == 1 }
        assertEquals(listOf(1L), state.tracks.map { it.id })
        assertEquals(listOf(2L), state.videos.map { it.id })
    }

    @Test
    fun `a deleted video leaves the list`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(
            tracks = listOf(sampleTrack),
            videos = listOf(
                sampleVideo.copy(id = 1L, title = "Kept"),
                sampleVideo.copy(id = 2L, title = "Gone"),
            ),
        )
        val viewModel = LibraryViewModel(repository)

        viewModel.onDeleted(LibraryMedium.VIDEO, 2L)

        val state = viewModel.uiState.first { it.videos.size == 1 }
        assertEquals(listOf(1L), state.videos.map { it.id })
        assertEquals(listOf(1L), state.tracks.map { it.id })
    }

    @Test
    fun `video summary stays blank before the first permission callback`() {
        val state = LibraryUiState(
            medium = LibraryMedium.VIDEO,
            videoPermission = LibraryPermissionState.Unknown,
        )

        assertEquals("", state.summary())
    }

    @Test
    fun `audio summary stays blank before the first permission callback`() {
        val state = LibraryUiState(
            medium = LibraryMedium.AUDIO,
            permission = LibraryPermissionState.Unknown,
        )

        assertEquals("", state.summary())
    }
}

private val sampleTrack = Track(
    id = 1L,
    title = "Title",
    artist = "Artist",
    album = null,
    durationMs = 1_000L,
    uri = "content://track/1",
)

private val sampleVideo = Video(
    id = 2L,
    title = "Clip",
    artist = "Channel",
    durationMs = 60_000L,
    width = 1920,
    height = 1080,
    uri = "content://video/2",
)

private class FakeLibraryRepository(
    tracks: List<Track> = emptyList(),
    videos: List<Video> = emptyList(),
    var audioFailure: Throwable? = null,
    var videoFailure: Throwable? = null,
) : LibraryRepository {
    private val trackState = MutableStateFlow(tracks)
    private val videoState = MutableStateFlow(videos)

    var refreshCount = 0
        private set

    val refreshes = mutableListOf<Pair<Boolean, Boolean>>()

    override fun observeTracks(): Flow<List<Track>> = trackState

    override fun observeVideos(): Flow<List<Video>> = videoState

    override suspend fun refresh(audio: Boolean, video: Boolean) {
        refreshCount++
        refreshes.add(audio to video)
        if (audio) audioFailure?.let { throw it }
        if (video) videoFailure?.let { throw it }
    }

    override suspend fun removeTrack(id: Long) {
        trackState.value = trackState.value.filterNot { it.id == id }
    }

    override suspend fun removeVideo(id: Long) {
        videoState.value = videoState.value.filterNot { it.id == id }
    }
}
