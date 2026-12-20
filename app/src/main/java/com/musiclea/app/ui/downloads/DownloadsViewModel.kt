package com.musiclea.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.cookieStoreIdFor
import com.musiclea.app.domain.engine.sharedSessionStoresFor
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.model.IN_FLIGHT_STATES
import com.musiclea.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Which attempts the queue shows.
 *
 * The queue holds songs and videos, and they are different things: one lands in the music
 * collection and the other in the movies one. The filter lets the user look at one at a time
 * without losing the other.
 */
enum class DownloadFilter(val label: String) {
    ALL(label = "Todos"),
    AUDIO(label = "Audio"),
    VIDEO(label = "Video"),
}

/** How the downloads queue orders what it shows. */
enum class DownloadSort(val label: String) {
    NEWEST(label = "Más reciente"),
    OLDEST(label = "Más antiguo"),
    NAME(label = "Nombre"),
    SIZE(label = "Tamaño"),
}

data class DownloadsUiState(
    val downloads: List<Download> = emptyList(),
    val progress: Map<String, Float> = emptyMap(),
    val transferStats: Map<String, String> = emptyMap(),
    /** Which medium the queue is showing. */
    val filter: DownloadFilter = DownloadFilter.ALL,
    /** How the queue orders its rows; newest first by default. */
    val sort: DownloadSort = DownloadSort.NEWEST,
    /** Text narrowing the visible rows by file name, title or artist. */
    val query: String = "",
) {
    /** The attempts left after filtering by medium and query, ordered by [sort]. */
    val visibleDownloads: List<Download>
        get() = arrangeDownloads(
            downloads = downloads,
            filter = filter,
            sort = sort,
            query = query,
        )
}

internal fun arrangeDownloads(
    downloads: List<Download>,
    filter: DownloadFilter,
    sort: DownloadSort,
    query: String,
): List<Download> {
    val byMedium = when (filter) {
        DownloadFilter.ALL -> downloads
        DownloadFilter.AUDIO -> downloads.filter { it.outputType == OutputType.AUDIO }
        DownloadFilter.VIDEO -> downloads.filter { it.outputType == OutputType.VIDEO }
    }
    val needle = query.trim()
    val matching = if (needle.isEmpty()) {
        byMedium
    } else {
        byMedium.filter { item ->
            item.title.contains(needle, ignoreCase = true) ||
                item.artist?.contains(needle, ignoreCase = true) == true ||
                item.qualityLabel?.contains(needle, ignoreCase = true) == true
        }
    }
    val byName = compareBy(String.CASE_INSENSITIVE_ORDER) { item: Download -> item.title }
    val comparator = when (sort) {
        DownloadSort.NEWEST -> compareByDescending<Download> { it.createdAt }.then(byName)
        DownloadSort.OLDEST -> compareBy<Download> { it.createdAt }.then(byName)
        DownloadSort.NAME -> byName
        DownloadSort.SIZE -> compareByDescending<Download> { it.bytesWritten }.then(byName)
    }
    return matching.sortedWith(comparator)
}

class DownloadsViewModel(
    private val repository: DownloadRepository,
    private val cookies: CookieStore? = null,
) : ViewModel() {

    private val filter = MutableStateFlow(DownloadFilter.ALL)
    private val sort = MutableStateFlow(DownloadSort.NEWEST)
    private val query = MutableStateFlow("")

    val uiState: StateFlow<DownloadsUiState> = combine(
        combine(
            repository.observeDownloads(),
            repository.observeProgress(),
            repository.observeTransferStats(),
        ) { downloads, progress, stats -> Triple(downloads, progress, stats) },
        filter,
        sort,
        query,
    ) { (downloads, progress, stats), filter, sort, query ->
        DownloadsUiState(
            downloads = downloads,
            progress = progress,
            transferStats = stats,
            filter = filter,
            sort = sort,
            query = query,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = DownloadsUiState(),
    )

    /** Stops the attempt running under [id] and marks it cancelled. */
    fun cancel(id: String) {
        repository.cancel(id)
    }

    /** Retries a failed or canceled attempt under [id]. */
    fun retry(id: String) {
        viewModelScope.launch {
            repository.retry(id)
        }
    }

    /** Removes a finished, failed or canceled attempt from the queue history. */
    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
        }
    }

    /** Removes all completed, failed and canceled entries from the queue history. */
    fun clearFinished() {
        viewModelScope.launch {
            repository.clearFinished()
        }
    }

    /** Retries every download currently in FAILED state. */
    fun retryAllFailed() {
        val failedIds = uiState.value.downloads
            .filter { it.state == DownloadState.FAILED }
            .map { it.id }
        if (failedIds.isEmpty()) return
        viewModelScope.launch {
            failedIds.forEach { repository.retry(it) }
        }
    }

    /** Cancels every download currently in flight. */
    fun cancelAllActive() {
        uiState.value.downloads
            .filter { it.state in IN_FLIGHT_STATES }
            .forEach { repository.cancel(it.id) }
    }

    /** Shows only the attempts of one medium, or all of them. */
    fun onFilterChange(filter: DownloadFilter) {
        this.filter.value = filter
    }

    /** Changes the order in which downloads are listed. */
    fun onSortChange(sort: DownloadSort) {
        this.sort.value = sort
    }

    /** Narrows the downloads list by file name, title or artist. */
    fun onQueryChange(query: String) {
        this.query.value = query
    }

    /** Stores fresh session cookies for [download]'s service and retries the download. */
    fun onReauthenticateAndRetry(download: Download, netscapeJar: String) {
        val service = cookieStoreIdFor(download.sourceUrl) ?: return
        val store = cookies ?: return
        viewModelScope.launch {
            if (store.import(service, netscapeJar) is CookieImport.Imported) {
                sharedSessionStoresFor(service)
                    .filter { it != service }
                    .forEach { sibling -> store.import(sibling, netscapeJar) }
                repository.start(
                    url = download.sourceUrl,
                    outputType = download.outputType,
                )
            }
        }
    }
}
