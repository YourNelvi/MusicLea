package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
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

        viewModel.onPermissionChanged(true)
        viewModel.onPermissionChanged(true)

        assertEquals(1, repository.refreshCount)
    }

    @Test
    fun `denying permission does not scan`() = runTest(dispatcher.scheduler) {
        val repository = FakeLibraryRepository()
        val viewModel = LibraryViewModel(repository)

        viewModel.onPermissionChanged(false)

        val state = viewModel.uiState.first { it.permission == LibraryPermissionState.Denied }
        assertEquals(0, repository.refreshCount)
        assertEquals(LibraryPermissionState.Denied, state.permission)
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
    fun `the empty state only exists after a clean scan`() {
        assertFalse(LibraryUiState().isEmpty)
        assertTrue(LibraryUiState(hasScanned = true).isEmpty)
        assertFalse(LibraryUiState(hasScanned = true, isScanning = true).isEmpty)
        assertFalse(LibraryUiState(hasScanned = true, scanFailed = true).isEmpty)
        assertFalse(LibraryUiState(hasScanned = true, tracks = listOf(sampleTrack)).isEmpty)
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

private class FakeLibraryRepository(
    var failure: Throwable? = null,
) : LibraryRepository {
    private val tracks = MutableStateFlow<List<Track>>(emptyList())

    var refreshCount = 0
        private set

    override fun observeTracks(): Flow<List<Track>> = tracks

    override suspend fun refresh() {
        refreshCount++
        failure?.let { throw it }
    }
}
