package com.musiclea.app.ui.downloads

import com.musiclea.app.data.download.FakeDownloadRepository
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModelTest {

    private val repository = FakeDownloadRepository()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the queue shows every attempt until a filter is chosen`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.publish(listOf(song(), video()))
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)

        assertEquals(
            listOf("song", "video"),
            viewModel.uiState.value.visibleDownloads.map { it.id },
        )
    }

    @Test
    fun `the video filter leaves only the videos`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.publish(listOf(song(), video()))
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)

        viewModel.onFilterChange(DownloadFilter.VIDEO)

        assertEquals(
            listOf("video"),
            viewModel.uiState.value.visibleDownloads.map { it.id },
        )
        assertEquals(DownloadFilter.VIDEO, viewModel.uiState.value.filter)
    }

    @Test
    fun `the audio filter leaves only the songs`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.publish(listOf(song(), video()))
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)

        viewModel.onFilterChange(DownloadFilter.AUDIO)

        assertEquals(
            listOf("song"),
            viewModel.uiState.value.visibleDownloads.map { it.id },
        )
    }

    @Test
    fun `the filter keeps the attempts that are still there`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.publish(listOf(song(), video()))
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)
        viewModel.onFilterChange(DownloadFilter.VIDEO)

        repository.publish(listOf(song()))

        assertEquals(emptyList<String>(), viewModel.uiState.value.visibleDownloads.map { it.id })
    }

    @Test
    fun `downloads default to newest first and can be reordered by oldest, name or size`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val older = download("older", OutputType.AUDIO, title = "Bravo", createdAt = 100L, bytesWritten = 5_000L)
        val newest = download("newest", OutputType.VIDEO, title = "Charlie", createdAt = 300L, bytesWritten = 1_000L)
        val middle = download("middle", OutputType.AUDIO, title = "Alpha", createdAt = 200L, bytesWritten = 9_000L)
        repository.publish(listOf(older, newest, middle))
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)

        assertEquals(DownloadSort.NEWEST, viewModel.uiState.value.sort)
        assertEquals(listOf("newest", "middle", "older"), viewModel.uiState.value.visibleDownloads.map { it.id })

        viewModel.onSortChange(DownloadSort.OLDEST)
        assertEquals(listOf("older", "middle", "newest"), viewModel.uiState.value.visibleDownloads.map { it.id })

        viewModel.onSortChange(DownloadSort.NAME)
        assertEquals(listOf("middle", "older", "newest"), viewModel.uiState.value.visibleDownloads.map { it.id })

        viewModel.onSortChange(DownloadSort.SIZE)
        assertEquals(listOf("middle", "older", "newest"), viewModel.uiState.value.visibleDownloads.map { it.id })
    }

    @Test
    fun `search narrows downloads by file name or artist`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        repository.publish(
            listOf(
                download("a", OutputType.AUDIO, title = "Sunset Lover", artist = "Petit Biscuit", createdAt = 200L),
                download("b", OutputType.VIDEO, title = "Beach Reel", artist = "Traveler", createdAt = 100L),
            ),
        )
        val viewModel = DownloadsViewModel(repository)
        observe(viewModel)

        viewModel.onQueryChange("reel")
        assertEquals(listOf("b"), viewModel.uiState.value.visibleDownloads.map { it.id })

        viewModel.onQueryChange("biscuit")
        assertEquals(listOf("a"), viewModel.uiState.value.visibleDownloads.map { it.id })
    }

    /** The state only flows while something watches it, so reading it once is not enough. */
    private fun TestScope.observe(viewModel: DownloadsViewModel): List<DownloadsUiState> {
        val states = mutableListOf<DownloadsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states.add(it) }
        }
        return states
    }

    private fun song() = download("song", OutputType.AUDIO)

    private fun video() = download("video", OutputType.VIDEO)

    private fun download(
        id: String,
        outputType: OutputType,
        title: String = id,
        artist: String = "Artist",
        createdAt: Long = 0L,
        bytesWritten: Long = 1_000L,
    ) = Download(
        id = id,
        sourceUrl = "https://example.com/$id",
        sourceId = id,
        title = title,
        artist = artist,
        durationMs = 60_000L,
        thumbnailUrl = null,
        state = DownloadState.COMPLETED,
        bytesWritten = bytesWritten,
        destinationUri = "content://media/external/audio/media/$id",
        errorMessage = null,
        outputType = outputType,
        createdAt = createdAt,
    )
}
