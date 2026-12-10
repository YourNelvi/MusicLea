package com.musiclea.app.data.publish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStorePublisherTest {

    @Test
    fun `builds the name from the title, the artist and the extension`() {
        assertEquals("Song - Artist.m4a", displayName("Song", "Artist", "m4a"))
    }

    @Test
    fun `keeps the name clean when the source reports no artist`() {
        assertEquals("Song.m4a", displayName("Song", null, "m4a"))
        assertEquals("Song.m4a", displayName("Song", "   ", "m4a"))
    }

    @Test
    fun `replaces the characters a file name cannot hold`() {
        assertEquals("AC_DC_ Back in Black.mp3", displayName("AC/DC: Back in Black", null, "mp3"))
    }

    @Test
    fun `replaces the characters a file name cannot hold in the artist too`() {
        assertEquals(
            "Back in Black - AC_DC_.mp3",
            displayName("Back in Black", "AC/DC:", "mp3"),
        )
    }

    @Test
    fun `keeps the punctuation a file name can hold`() {
        assertEquals(
            "Lo-Fi - Live (Remaster).mp3",
            displayName("Lo-Fi - Live (Remaster)", null, "mp3"),
        )
    }

    @Test
    fun `replaces the control characters a file name cannot hold`() {
        assertEquals("Song_2024.mp3", displayName("Song\u00072024", null, "mp3"))
    }

    @Test
    fun `falls back to a name when the title is empty`() {
        assertEquals("Unknown.mp3", displayName("   ", null, "mp3"))
    }

    @Test
    fun `omits the extension when there is none`() {
        assertEquals("Song", displayName("Song", null, ""))
    }

    @Test
    fun `maps the known audio extensions to their media types`() {
        assertEquals("audio/mp4", mimeTypeOf("m4a"))
        assertEquals("audio/mp4", mimeTypeOf("M4A"))
        assertEquals("audio/mpeg", mimeTypeOf("mp3"))
        assertEquals("audio/webm", mimeTypeOf("webm"))
        assertEquals("audio/flac", mimeTypeOf("flac"))
    }

    @Test
    fun `falls back to a generic audio type for an unknown extension`() {
        val type = mimeTypeOf("xyz")

        assertTrue(type.startsWith("audio/"))
    }
}
