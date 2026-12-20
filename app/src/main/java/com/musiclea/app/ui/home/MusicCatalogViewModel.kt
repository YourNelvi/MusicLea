package com.musiclea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.catalog.CatalogCollection
import com.musiclea.app.domain.catalog.CatalogPlaylist
import com.musiclea.app.domain.catalog.CatalogSearchFilter
import com.musiclea.app.domain.catalog.CatalogSong
import com.musiclea.app.domain.catalog.MusicCatalog
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.sharedSessionStoresFor
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.StartDownload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CatalogTab(val label: String) {
    SEARCH("Buscar canciones"),
    LIBRARY("Mi biblioteca"),
}

data class MusicCatalogUiState(
    val tab: CatalogTab = CatalogTab.SEARCH,
    val searchFilter: CatalogSearchFilter = CatalogSearchFilter.SONGS,
    val query: String = "",
    val searching: Boolean = false,
    val hasSearched: Boolean = false,
    val results: List<CatalogSong> = emptyList(),
    val collectionResults: List<CatalogCollection> = emptyList(),
    val searchError: String? = null,
    val queuedIds: Set<String> = emptySet(),
    val message: String? = null,
    val hasSession: Boolean = false,
    val loadingPlaylists: Boolean = false,
    val playlists: List<CatalogPlaylist> = emptyList(),
    val libraryError: String? = null,
)

class MusicCatalogViewModel(
    private val catalog: MusicCatalog,
    private val repository: DownloadRepository,
    private val cookies: CookieStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MusicCatalogUiState())
    val uiState: StateFlow<MusicCatalogUiState> = _uiState.asStateFlow()

    private var searchGeneration = 0L

    init {
        refreshSession()
    }

    fun refreshSession() {
        val active = cookies.status(CookieStoreId.YOUTUBE_MUSIC).exists ||
            cookies.status(CookieStoreId.YOUTUBE).exists
        _uiState.update { it.copy(hasSession = active) }
    }

    fun onTabChange(tab: CatalogTab) {
        _uiState.update { it.copy(tab = tab) }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun onSearchFilterChange(filter: CatalogSearchFilter) {
        val changed = _uiState.value.searchFilter != filter
        _uiState.update { it.copy(searchFilter = filter) }
        if (changed && _uiState.value.query.isNotBlank()) {
            onSearch()
        }
    }

    fun onSearch() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return

        val filter = _uiState.value.searchFilter
        val generation = ++searchGeneration
        _uiState.update {
            it.copy(
                searching = true,
                searchError = null,
                message = null,
            )
        }
        viewModelScope.launch {
            try {
                when (filter) {
                    CatalogSearchFilter.SONGS -> {
                        val found = catalog.searchSongs(q)
                        _uiState.update { state ->
                            if (generation != searchGeneration) return@update state
                            state.copy(
                                searching = false,
                                hasSearched = true,
                                results = found,
                                collectionResults = emptyList(),
                                searchError = if (found.isEmpty()) "Sin resultados para \"$q\"" else null,
                            )
                        }
                    }

                    CatalogSearchFilter.ALBUMS -> {
                        val found = catalog.searchAlbums(q)
                        _uiState.update { state ->
                            if (generation != searchGeneration) return@update state
                            state.copy(
                                searching = false,
                                hasSearched = true,
                                results = emptyList(),
                                collectionResults = found,
                                searchError = if (found.isEmpty()) "Sin álbumes para \"$q\"" else null,
                            )
                        }
                    }

                    CatalogSearchFilter.PLAYLISTS -> {
                        val found = catalog.searchPlaylists(q)
                        _uiState.update { state ->
                            if (generation != searchGeneration) return@update state
                            state.copy(
                                searching = false,
                                hasSearched = true,
                                results = emptyList(),
                                collectionResults = found,
                                searchError = if (found.isEmpty()) "Sin playlists para \"$q\"" else null,
                            )
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { state ->
                    if (generation != searchGeneration) return@update state
                    state.copy(
                        searching = false,
                        hasSearched = true,
                        results = emptyList(),
                        collectionResults = emptyList(),
                        searchError = "No se pudo buscar en YouTube Music. Revisa tu conexión.",
                    )
                }
            }
        }
    }

    fun onDownloadSong(song: CatalogSong) {
        if (song.videoId in _uiState.value.queuedIds) return
        viewModelScope.launch {
            when (
                val result = repository.start(
                    url = song.url,
                    outputType = OutputType.AUDIO,
                    knownSource = ResolvedSource(
                        sourceId = song.videoId,
                        title = song.title,
                        artist = song.artists,
                        durationMs = song.durationMs,
                        thumbnailUrl = song.thumbnailUrl,
                    ),
                )
            ) {
                is StartDownload.Started -> {
                    _uiState.update { state ->
                        state.copy(
                            queuedIds = state.queuedIds + song.videoId,
                            message = "\"${song.title}\" se agregó a Descargas",
                        )
                    }
                }
                is StartDownload.Rejected -> {
                    _uiState.update { it.copy(message = result.reason) }
                }
            }
        }
    }

    fun onLoadPlaylists() {
        val current = _uiState.value
        if (!current.hasSession || current.loadingPlaylists) return

        _uiState.update { it.copy(loadingPlaylists = true, libraryError = null) }
        viewModelScope.launch {
            try {
                val list = catalog.libraryPlaylists()
                _uiState.update {
                    it.copy(
                        loadingPlaylists = false,
                        playlists = list,
                        libraryError = if (list.isEmpty()) "No hay playlists en tu cuenta" else null,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        loadingPlaylists = false,
                        libraryError = "No se pudieron cargar tus playlists. Vuelve a iniciar sesión si el problema sigue.",
                    )
                }
            }
        }
    }

    fun onSessionCaptured(jar: String) {
        val stores = sharedSessionStoresFor(CookieStoreId.YOUTUBE_MUSIC)
        var anyImported = false
        for (storeId in stores) {
            if (cookies.import(storeId, jar) is CookieImport.Imported) {
                anyImported = true
            }
        }
        refreshSession()
        if (anyImported) {
            _uiState.update { it.copy(message = "Sesión de YouTube Music iniciada") }
            onLoadPlaylists()
        } else {
            _uiState.update { it.copy(message = "No se pudo guardar la sesión") }
        }
    }
}
