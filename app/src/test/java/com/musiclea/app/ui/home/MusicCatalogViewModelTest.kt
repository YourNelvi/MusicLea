package com.musiclea.app.ui.home

import com.musiclea.app.data.download.FakeDownloadRepository
import com.musiclea.app.data.engine.FakeCookieStore
import com.musiclea.app.domain.catalog.CatalogPlaylist
import com.musiclea.app.domain.catalog.CatalogSong
import com.musiclea.app.domain.catalog.MusicCatalog
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MusicCatalogViewModelTest {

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
    fun `search success sets results and clears searching`() = runTest {
        val song = CatalogSong("id1", "Canción", "Artista", "Álbum", 180_000L, null)
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(songs = listOf(song)),
            repository = FakeDownloadRepository(),
            cookies = FakeCookieStore(),
        )

        viewModel.onQueryChange("canción")
        viewModel.onSearch()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.searching)
        assertTrue(state.hasSearched)
        assertEquals(listOf(song), state.results)
        assertNull(state.searchError)
    }

    @Test
    fun `empty search sets no results message`() = runTest {
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(songs = emptyList()),
            repository = FakeDownloadRepository(),
            cookies = FakeCookieStore(),
        )

        viewModel.onQueryChange("nada")
        viewModel.onSearch()
        advanceUntilIdle()

        assertEquals("Sin resultados para \"nada\"", viewModel.uiState.value.searchError)
    }

    @Test
    fun `search exception sets connection error`() = runTest {
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(searchError = RuntimeException("boom")),
            repository = FakeDownloadRepository(),
            cookies = FakeCookieStore(),
        )

        viewModel.onQueryChange("algo")
        viewModel.onSearch()
        advanceUntilIdle()

        assertEquals(
            "No se pudo buscar en YouTube Music. Revisa tu conexión.",
            viewModel.uiState.value.searchError,
        )
    }

    @Test
    fun `onDownloadSong starts audio download and queues song`() = runTest {
        val repo = FakeDownloadRepository()
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(),
            repository = repo,
            cookies = FakeCookieStore(),
        )
        val song = CatalogSong("vid99", "Mi Tema", "Artista", null, null, null)

        viewModel.onDownloadSong(song)
        advanceUntilIdle()

        assertEquals(song.url, repo.requestedUrl)
        assertEquals(OutputType.AUDIO, repo.requestedOutputType)
        assertTrue("vid99" in viewModel.uiState.value.queuedIds)
        assertEquals("\"Mi Tema\" se agregó a Descargas", viewModel.uiState.value.message)
    }

    @Test
    fun `onDownloadSong shows rejection reason when rejected`() = runTest {
        val repo = FakeDownloadRepository().apply {
            startResult = StartDownload.Rejected("Solo Wi-Fi")
        }
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(),
            repository = repo,
            cookies = FakeCookieStore(),
        )
        val song = CatalogSong("vid99", "Mi Tema", "Artista", null, null, null)

        viewModel.onDownloadSong(song)
        advanceUntilIdle()

        assertFalse("vid99" in viewModel.uiState.value.queuedIds)
        assertEquals("Solo Wi-Fi", viewModel.uiState.value.message)
    }

    @Test
    fun `onSessionCaptured imports into youtube and youtube music`() = runTest {
        val cookies = FakeCookieStore().apply {
            importResult = CookieImport.Imported(5)
        }
        val viewModel = MusicCatalogViewModel(
            catalog = FakeCatalog(playlists = listOf(CatalogPlaylist("PL1", "Rock"))),
            repository = FakeDownloadRepository(),
            cookies = cookies,
        )

        viewModel.onSessionCaptured("# Netscape")
        advanceUntilIdle()

        assertTrue(cookies.status(CookieStoreId.YOUTUBE_MUSIC).exists)
        assertTrue(cookies.status(CookieStoreId.YOUTUBE).exists)
        assertTrue(viewModel.uiState.value.hasSession)
        assertEquals(1, viewModel.uiState.value.playlists.size)
    }

    private class FakeCatalog(
        private val songs: List<CatalogSong> = emptyList(),
        private val playlists: List<CatalogPlaylist> = emptyList(),
        private val searchError: Throwable? = null,
    ) : MusicCatalog {
        override suspend fun searchSongs(query: String, limit: Int): List<CatalogSong> {
            searchError?.let { throw it }
            return songs
        }

        override suspend fun libraryPlaylists(): List<CatalogPlaylist> = playlists
    }
}
