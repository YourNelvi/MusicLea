package com.musiclea.app.data.publish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStorePublisherTest {

    @Test
    fun `builds the name from the title and the extension`() {
        assertEquals("Song.m4a", displayName("Song", "m4a"))
    }

    @Test
    fun `replaces the characters a file name cannot hold`() {
        assertEquals("AC_DC_ Back in Black.mp3", displayName("AC/DC: Back in Black", "mp3"))
    }

    @Test
    fun `keeps the punctuation a file name can hold`() {
        assertEquals("Lo-Fi - Live (Remaster).mp3", displayName("Lo-Fi - Live (Remaster)", "mp3"))
    }

    @Test
    fun `replaces the control characters a file name cannot hold`() {
        assertEquals("Song_2024.mp3", displayName("Song\u00072024", "mp3"))
    }

    @Test
    fun `falls back to a name when the title is empty`() {
        assertEquals("Unknown.mp3", displayName("   ", "mp3"))
    }

    @Test
    fun `omits the extension when there is none`() {
        assertEquals("Song", displayName("Song", ""))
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
