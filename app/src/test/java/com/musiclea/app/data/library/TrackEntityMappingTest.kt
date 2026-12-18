package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The library screen draws the cover of whatever album id reaches the domain model, so a mapper
 * that drops it leaves every row with the music mark while the art address itself stays correct.
 */
class TrackEntityMappingTest {

    @Test
    fun `the album id reaches the domain model`() {
        assertEquals(42L, entity(albumId = 42L).toDomain().albumId)
    }

    @Test
    fun `a track without an album stays without one`() {
        assertNull(entity(albumId = null).toDomain().albumId)
    }

    @Test
    fun `the size and date reach the domain model and default to zero`() {
        val measured = entity(albumId = null, sizeBytes = 9_000L, dateAddedMs = 1_700_000_000_000L)
            .toDomain()

        assertEquals(9_000L, measured.sizeBytes)
        assertEquals(1_700_000_000_000L, measured.dateAddedMs)
        assertEquals(0L, entity(albumId = null).toDomain().sizeBytes)
        assertEquals(0L, entity(albumId = null).toDomain().dateAddedMs)
    }

    private fun entity(
        albumId: Long?,
        sizeBytes: Long = 0L,
        dateAddedMs: Long = 0L,
    ) = TrackEntity(
        id = 17L,
        title = "Me at the zoo",
        artist = "jawed",
        album = null,
        durationMs = 19_000L,
        uri = "content://media/external/audio/media/17",
        albumId = albumId,
        sizeBytes = sizeBytes,
        dateAddedMs = dateAddedMs,
    )
}
