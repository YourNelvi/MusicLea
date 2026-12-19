package com.musiclea.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoRowMapperTest {

    @Test
    fun `maps every reported field`() {
        val entity = row().toVideoEntity()

        assertEquals(7L, entity.id)
        assertEquals("Title", entity.title)
        assertEquals("Artist", entity.artist)
        assertEquals(180_000L, entity.durationMs)
        assertEquals(1920, entity.width)
        assertEquals(1080, entity.height)
    }

    @Test
    fun `falls back to an unknown title and artist when the device reports none`() {
        val entity = row(title = "  ", artist = "<unknown>").toVideoEntity()

        assertEquals("Título desconocido", entity.title)
        assertEquals("Artista desconocido", entity.artist)
    }

    @Test
    fun `rejects a negative duration`() {
        assertEquals(0L, row(durationMs = -5L).toVideoEntity().durationMs)
    }

    @Test
    fun `drops a size the device does not know instead of storing a zero`() {
        val entity = row(width = 0, height = null).toVideoEntity()

        assertNull(entity.width)
        assertNull(entity.height)
    }

    @Test
    fun `builds the video collection uri from the id`() {
        assertEquals(
            "content://media/external/video/media/7",
            row().toVideoEntity().uri,
        )
    }

    @Test
    fun `keeps the size and turns the reported date into milliseconds`() {
        val entity = row(sizeBytes = 9_000_000L, dateAddedSeconds = 1_700_000_000L).toVideoEntity()

        assertEquals(9_000_000L, entity.sizeBytes)
        assertEquals(1_700_000_000_000L, entity.dateAddedMs)
    }

    @Test
    fun `rejects a negative size and date`() {
        val entity = row(sizeBytes = -1L, dateAddedSeconds = -5L).toVideoEntity()

        assertEquals(0L, entity.sizeBytes)
        assertEquals(0L, entity.dateAddedMs)
    }

    @Test
    fun `clamps the smallest negative value to zero instead of overflowing`() {
        val entity = row(sizeBytes = Long.MIN_VALUE, dateAddedSeconds = Long.MIN_VALUE).toVideoEntity()

        assertEquals(0L, entity.sizeBytes)
        assertEquals(0L, entity.dateAddedMs)
    }
}

private fun row(
    id: Long = 7L,
    title: String? = "Title",
    artist: String? = "Artist",
    durationMs: Long = 180_000L,
    width: Int? = 1920,
    height: Int? = 1080,
    sizeBytes: Long = 0L,
    dateAddedSeconds: Long = 0L,
): VideoRow = VideoRow(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    width = width,
    height = height,
    sizeBytes = sizeBytes,
    dateAddedSeconds = dateAddedSeconds,
)
