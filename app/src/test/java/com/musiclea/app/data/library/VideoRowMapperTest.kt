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

        assertEquals("Unknown title", entity.title)
        assertEquals("Unknown artist", entity.artist)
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
}

private fun row(
    id: Long = 7L,
    title: String? = "Title",
    artist: String? = "Artist",
    durationMs: Long = 180_000L,
    width: Int? = 1920,
    height: Int? = 1080,
): VideoRow = VideoRow(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    width = width,
    height = height,
)
