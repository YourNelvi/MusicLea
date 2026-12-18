package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryDetailsTest {

    @Test
    fun `a size of zero means the device did not report one`() {
        assertEquals("Not reported", formatBytes(0L))
        assertEquals("Not reported", formatBytes(-5L))
    }

    @Test
    fun `a size reads in the largest unit that fits`() {
        assertEquals("512 B", formatBytes(512L))
        assertEquals("1.0 KB", formatBytes(1_024L))
        assertEquals("1.5 MB", formatBytes(1_572_864L))
        assertEquals("2.0 GB", formatBytes(2_147_483_648L))
    }

    @Test
    fun `a date of zero means the device did not report one`() {
        assertEquals("Not reported", formatDateAdded(0L))
        assertEquals("Not reported", formatDateAdded(-5L))
    }

    @Test
    fun `a reported date reads as a calendar day`() {
        assertEquals(
            "2023-11-14",
            formatDateAdded(1_700_000_000_000L, ZoneId.of("UTC")),
        )
    }

    @Test
    fun `a track details keep the album and the audio medium`() {
        val details = song.toDetails()

        assertEquals(LibraryMedium.AUDIO, details.medium)
        assertEquals(1L, details.id)
        assertEquals("Midnight City", details.title)
        assertEquals("M83 · Hurry Up", details.subtitle)
        assertEquals("3:30", details.length())
        assertEquals("4.0 MB", details.size())
        assertEquals("Not reported", details.resolution())
        assertEquals("content://media/external/audio/media/1", details.uri)
    }

    @Test
    fun `a video details show its resolution and the video medium`() {
        val details = clip.toDetails()

        assertEquals(LibraryMedium.VIDEO, details.medium)
        assertEquals(2L, details.id)
        assertEquals("Clip", details.title)
        assertEquals("Channel", details.subtitle)
        assertEquals("1920 × 1080", details.resolution())
        assertEquals("content://media/external/video/media/2", details.uri)
    }
}

private val song = Track(
    id = 1L,
    title = "Midnight City",
    artist = "M83",
    album = "Hurry Up",
    durationMs = 210_000L,
    uri = "content://media/external/audio/media/1",
    sizeBytes = 4_194_304L,
    dateAddedMs = 0L,
)

private val clip = Video(
    id = 2L,
    title = "Clip",
    artist = "Channel",
    durationMs = 60_000L,
    width = 1920,
    height = 1080,
    uri = "content://media/external/video/media/2",
    sizeBytes = 9_000_000L,
    dateAddedMs = 1_700_000_000_000L,
)
