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

        assertEquals(listOf(true to false, true to true), repository.refreshes)
        val state = viewModel.uiState.first { it.videoPermission == LibraryPermissionState.Granted }
        assertEquals(LibraryPermissionState.Granted, state.videoPermission)
    }

    @Test
    fun `a failed scan is reported and clears the scanning flag`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(failure = IllegalStateException("unreadable"))
        val viewModel = LibraryViewModel(repository)

        viewModel.refresh()

        val state = viewModel.uiState.first { it.hasScanned }
        assertTrue(state.scanFailed)
        assertFalse(state.isScanning)
    }

    @Test
    fun `a later scan clears the previous failure`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository(failure = IllegalStateException("unreadable"))
        val viewModel = LibraryViewModel(repository)
        viewModel.refresh()
        assertTrue(viewModel.uiState.first { it.hasScanned }.scanFailed)

        repository.failure = null
        viewModel.refresh()

        assertFalse(viewModel.uiState.first { it.hasScanned && !it.scanFailed }.scanFailed)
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
        assertFalse(LibraryUiState(hasScanned = true, scanFailed = true).audioEmpty)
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
        assertFalse(granted.copy(scanFailed = true).videoEmpty)
        assertFalse(granted.copy(videos = listOf(sampleVideo)).videoEmpty)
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
    var failure: Throwable? = null,
) : LibraryRepository {
    private val tracks = MutableStateFlow<List<Track>>(emptyList())
    private val videos = MutableStateFlow<List<Video>>(emptyList())

    var refreshCount = 0
        private set

    val refreshes = mutableListOf<Pair<Boolean, Boolean>>()

    override fun observeTracks(): Flow<List<Track>> = tracks

    override fun observeVideos(): Flow<List<Video>> = videos

    override suspend fun refresh(audio: Boolean, video: Boolean) {
        refreshCount++
        refreshes.add(audio to video)
        failure?.let { throw it }
    }
}
