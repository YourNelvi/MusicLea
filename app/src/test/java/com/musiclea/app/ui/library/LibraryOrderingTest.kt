package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryOrderingTest {

    @Test
    fun `a blank query keeps every item`() {
        val tracks = listOf(track(id = 1, title = "Alpha"), track(id = 2, title = "Beta"))

        assertEquals(listOf(1L, 2L), arrangeTracks(tracks, query = "   ", sort = LibrarySort.NAME).map { it.id })
    }

    @Test
    fun `the query matches title, artist and album ignoring case`() {
        val tracks = listOf(
            track(id = 1, title = "Midnight City", artist = "M83", album = "Hurry Up"),
            track(id = 2, title = "Teardrop", artist = "Massive Attack", album = "Mezzanine"),
        )

        assertEquals(listOf(1L), arrangeTracks(tracks, query = " midnight ", sort = LibrarySort.NAME).map { it.id })
        assertEquals(listOf(2L), arrangeTracks(tracks, query = "ATTACK", sort = LibrarySort.NAME).map { it.id })
        assertEquals(listOf(2L), arrangeTracks(tracks, query = "mezz", sort = LibrarySort.NAME).map { it.id })
    }

    @Test
    fun `a video is matched by its title and channel`() {
        val videos = listOf(
            video(id = 1, title = "Sunset", artist = "Petit Biscuit"),
            video(id = 2, title = "Night Drive", artist = "Chromeo"),
        )

        assertEquals(listOf(2L), arrangeVideos(videos, query = "chromeo", sort = LibrarySort.NAME).map { it.id })
        assertEquals(listOf(1L), arrangeVideos(videos, query = "SUNSET", sort = LibrarySort.NAME).map { it.id })
    }

    @Test
    fun `the name order ignores case`() {
        val tracks = listOf(track(id = 1, title = "beta"), track(id = 2, title = "Alpha"))

        assertEquals(listOf(2L, 1L), arrangeTracks(tracks, query = "", sort = LibrarySort.NAME).map { it.id })
    }

    @Test
    fun `the date order puts the newest first and the unknown date last`() {
        val tracks = listOf(
            track(id = 1, title = "Old", dateAddedMs = 1_000L),
            track(id = 2, title = "Unknown", dateAddedMs = 0L),
            track(id = 3, title = "New", dateAddedMs = 3_000L),
        )

        assertEquals(
            listOf(3L, 1L,2L),
            arrangeTracks(tracks, query = "", sort = LibrarySort.DATE).map { it.id },
        )
    }

    @Test
    fun `the size order puts the largest first and breaks ties by name`() {
        val videos = listOf(
            video(id = 1, title = "Zebra", sizeBytes = 5_000L),
            video(id = 2, title = "Alpha", sizeBytes = 5_000L),
            video(id = 3, title = "Big", sizeBytes = 9_000L),
        )

        assertEquals(
            listOf(3L, 2L, 1L),
            arrangeVideos(videos, query = "", sort = LibrarySort.SIZE).map { it.id },
        )
    }

    @Test
    fun `a query and a sort work together`() {
        val tracks = listOf(
            track(id = 1, title = "Love Song", dateAddedMs = 1_000L),
            track(id = 2, title = "Other", dateAddedMs = 9_000L),
            track(id = 3, title = "Love Again", dateAddedMs = 5_000L),
        )

        val arranged = arrangeTracks(tracks, query = "love", sort = LibrarySort.DATE)

        assertEquals(listOf(3L, 1L), arranged.map { it.id })
        assertTrue(arranged.all { it.title.contains("Love") })
    }
}

private fun track(
    id: Long,
    title: String,
    artist: String = "Artist",
    album: String? = null,
    sizeBytes: Long = 0L,
    dateAddedMs: Long = 0L,
): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = 1_000L,
    uri = "content://track/$id",
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
)

private fun video(
    id: Long,
    title: String,
    artist: String = "Channel",
    sizeBytes: Long = 0L,
    dateAddedMs: Long = 0L,
): Video = Video(
    id = id,
    title = title,
    artist = artist,
    durationMs = 1_000L,
    width = 1920,
    height = 1080,
    uri = "content://video/$id",
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
)
