package com.musiclea.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaRowMapperTest {

    @Test
    fun `maps every reported field`() {
        val entity = row().toTrackEntity()

        assertEquals(7L, entity.id)
        assertEquals("Title", entity.title)
        assertEquals("Artist", entity.artist)
        assertEquals("Album", entity.album)
        assertEquals(180_000L, entity.durationMs)
    }

    @Test
    fun `falls back to an unknown title when the title is missing`() {
        assertEquals("Unknown title", row(title = null).toTrackEntity().title)
        assertEquals("Unknown title", row(title = "   ").toTrackEntity().title)
    }

    @Test
    fun `falls back to an unknown artist when the artist is missing`() {
        assertEquals("Unknown artist", row(artist = null).toTrackEntity().artist)
        assertEquals("Unknown artist", row(artist = "  ").toTrackEntity().artist)
    }

    @Test
    fun `never stores the literal unknown marker`() {
        val entity = row(artist = "<unknown>", album = "<unknown>").toTrackEntity()

        assertEquals("Unknown artist", entity.artist)
        assertNull(entity.album)
    }

    @Test
    fun `drops an empty album instead of storing a blank string`() {
        assertNull(row(album = "  ").toTrackEntity().album)
    }

    @Test
    fun `rejects a negative duration`() {
        assertEquals(0L, row(durationMs = -5L).toTrackEntity().durationMs)
    }

    @Test
    fun `builds the media store uri from the id`() {
        assertEquals(
            "content://media/external/audio/media/7",
            row().toTrackEntity().uri,
        )
    }
}

private fun row(
    id: Long = 7L,
    title: String? = "Title",
    artist: String? = "Artist",
    album: String? = "Album",
    durationMs: Long = 180_000L,
): MediaRow = MediaRow(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
)
