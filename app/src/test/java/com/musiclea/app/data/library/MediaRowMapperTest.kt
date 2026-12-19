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
        assertEquals("Título desconocido", row(title = null).toTrackEntity().title)
        assertEquals("Título desconocido", row(title = "   ").toTrackEntity().title)
    }

    @Test
    fun `falls back to an unknown artist when the artist is missing`() {
        assertEquals("Artista desconocido", row(artist = null).toTrackEntity().artist)
        assertEquals("Artista desconocido", row(artist = "  ").toTrackEntity().artist)
    }

    @Test
    fun `never stores the literal unknown marker`() {
        val entity = row(artist = "<unknown>", album = "<unknown>").toTrackEntity()

        assertEquals("Artista desconocido", entity.artist)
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

    @Test
    fun `collapses whitespace and the unknown marker together`() {
        val entity = row(
            title = " \t ",
            artist = " <unknown> ",
            album = " <unknown> ",
            durationMs = 0L,
        ).toTrackEntity()

        assertEquals("Título desconocido", entity.title)
        assertEquals("Artista desconocido", entity.artist)
        assertNull(entity.album)
        assertEquals(0L, entity.durationMs)
    }

    @Test
    fun `keeps a plain unknown word as a real album name`() {
        assertEquals("Unknown", row(album = "Unknown").toTrackEntity().album)
    }

    @Test
    fun `derives the uri for a zero id`() {
        assertEquals(
            "content://media/external/audio/media/0",
            row(id = 0L).toTrackEntity().uri,
        )
    }

    @Test
    fun `keeps the album id that addresses the art`() {
        assertEquals(42L, row(albumId = 42L).toTrackEntity().albumId)
    }

    @Test
    fun `drops an album id that points nowhere`() {
        assertNull(row(albumId = 0L).toTrackEntity().albumId)
        assertNull(row(albumId = null).toTrackEntity().albumId)
    }

    @Test
    fun `keeps the size and turns the reported date into milliseconds`() {
        val entity = row(sizeBytes = 4_000_000L, dateAddedSeconds = 1_700_000_000L).toTrackEntity()

        assertEquals(4_000_000L, entity.sizeBytes)
        assertEquals(1_700_000_000_000L, entity.dateAddedMs)
    }

    @Test
    fun `rejects a negative size and date`() {
        val entity = row(sizeBytes = -1L, dateAddedSeconds = -5L).toTrackEntity()

        assertEquals(0L, entity.sizeBytes)
        assertEquals(0L, entity.dateAddedMs)
    }

    @Test
    fun `clamps the smallest negative value to zero instead of overflowing`() {
        val entity = row(sizeBytes = Long.MIN_VALUE, dateAddedSeconds = Long.MIN_VALUE).toTrackEntity()

        assertEquals(0L, entity.sizeBytes)
        assertEquals(0L, entity.dateAddedMs)
    }
}

private fun row(
    id: Long = 7L,
    title: String? = "Title",
    artist: String? = "Artist",
    album: String? = "Album",
    durationMs: Long = 180_000L,
    albumId: Long? = 42L,
    sizeBytes: Long = 0L,
    dateAddedSeconds: Long = 0L,
): MediaRow = MediaRow(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    albumId = albumId,
    sizeBytes = sizeBytes,
    dateAddedSeconds = dateAddedSeconds,
)
