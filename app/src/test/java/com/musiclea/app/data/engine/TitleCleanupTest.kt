package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleCleanupTest {

    @Test
    fun `the words YouTube wraps a song in are removed`() {
        assertEquals("Song", cleanTitle("Song (Official Video)"))
        assertEquals("Song", cleanTitle("Song (Official Music Video)"))
        assertEquals("Song", cleanTitle("Song [Lyrics]"))
        assertEquals("Song", cleanTitle("Song (Audio Oficial)"))
        assertEquals("Song", cleanTitle("Song (En Vivo)"))
        assertEquals("Song", cleanTitle("Song (Prod. by Someone)"))
        assertEquals("Song", cleanTitle("Song (4K Remaster)"))
        assertEquals("Song", cleanTitle("Song [Official Audio]"))
    }

    @Test
    fun `a separator the removed fragment exposes goes with it`() {
        assertEquals("Song", cleanTitle("Song - (Official Video)"))
    }

    @Test
    fun `a title that carries no decoration is left alone`() {
        assertEquals("Solamente Tú", cleanTitle("Solamente Tú"))
        assertEquals("Nadie Sabe", cleanTitle("Nadie Sabe"))
    }

    @Test
    fun `the artist loses the channel decoration`() {
        assertEquals("Bad Bunny", cleanArtist("Bad Bunny - Topic"))
        assertEquals("Shakira", cleanArtist("ShakiraVEVO"))
        assertEquals("Shakira", cleanArtist("Shakira Official"))
        assertEquals("Rels B", cleanArtist("Rels B"))
    }

    @Test
    fun `the engine is told to clean the tags by default`() {
        val tokens = titleCleanupCommands(DownloadOptions())

        assertTrue(tokens.isNotEmpty())
        // Every option is one name and three values, so the command stays parseable.
        tokens.chunked(4).forEach { option ->
            assertEquals("--replace-in-metadata", option[0])
            assertTrue(option[1] in setOf("title", "meta_artist", "artist", "creator", "uploader"))
        }
    }

    @Test
    fun `artist metadata uses override when available and falls back to uploader`() {
        assertEquals(
            listOf(
                "--parse-metadata",
                "id:%(meta_artist)s",
                "--replace-in-metadata",
                "meta_artist",
                "^.*$",
                "Milo j, NICKI NICOLE",
            ),
            artistMetadataCommands(DownloadOptions(artistOverride = "Milo j, NICKI NICOLE")),
        )
        assertEquals(
            listOf("--parse-metadata", "uploader:%(meta_artist)s"),
            artistMetadataCommands(DownloadOptions(artistOverride = null)),
        )
    }

    @Test
    fun `asking for a clean file name implies the tag cleanup`() {
        val tokens = titleCleanupCommands(DownloadOptions(cleanTitle = false, cleanFileName = true))

        assertTrue(tokens.isNotEmpty())
    }

    @Test
    fun `nothing is rewritten when the cleanup is off`() {
        assertTrue(
            titleCleanupCommands(DownloadOptions(cleanTitle = false, cleanFileName = false)).isEmpty(),
        )
    }
}
