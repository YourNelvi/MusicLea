package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video

/** How the library orders what it shows. */
enum class LibrarySort(val label: String) {
    NAME(label = "Name"),
    DATE(label = "Date"),
    SIZE(label = "Size"),
}

/** The audio rows that match [query], ordered by [sort]. */
internal fun arrangeTracks(
    tracks: List<Track>,
    query: String,
    sort: LibrarySort,
): List<Track> = arrange(
    items = tracks,
    query = query,
    sort = sort,
    matches = { track, needle ->
        track.title.contains(needle, ignoreCase = true) ||
            track.artist.contains(needle, ignoreCase = true) ||
            track.album?.contains(needle, ignoreCase = true) == true
    },
    title = Track::title,
    dateAddedMs = Track::dateAddedMs,
    sizeBytes = Track::sizeBytes,
)

/** The video rows that match [query], ordered by [sort]. */
internal fun arrangeVideos(
    videos: List<Video>,
    query: String,
    sort: LibrarySort,
): List<Video> = arrange(
    items = videos,
    query = query,
    sort = sort,
    matches = { video, needle ->
        video.title.contains(needle, ignoreCase = true) ||
            video.artist.contains(needle, ignoreCase = true)
    },
    title = Video::title,
    dateAddedMs = Video::dateAddedMs,
    sizeBytes = Video::sizeBytes,
)

/**
 * Narrows by [query] and orders by [sort] in one pass.
 *
 * A blank query keeps everything. The name order ignores case; the date and size orders put the
 * biggest or newest first and fall back to the name, so two items with the same number never
 * trade places between two reads. An item whose device reported no date or no size carries zero
 * and therefore sinks to the end of a descending order, which is where "unknown" belongs.
 */
private fun <T> arrange(
    items: List<T>,
    query: String,
    sort: LibrarySort,
    matches: (T, String) -> Boolean,
    title: (T) -> String,
    dateAddedMs: (T) -> Long,
    sizeBytes: (T) -> Long,
): List<T> {
    val needle = query.trim()
    val matching = if (needle.isEmpty()) items else items.filter { matches(it, needle) }
    val byName = compareBy(String.CASE_INSENSITIVE_ORDER) { item: T -> title(item) }
    val comparator = when (sort) {
        LibrarySort.NAME -> byName
        LibrarySort.DATE -> compareByDescending<T> { dateAddedMs(it) }.then(byName)
        LibrarySort.SIZE -> compareByDescending<T> { sizeBytes(it) }.then(byName)
    }
    return matching.sortedWith(comparator)
}
