package com.musiclea.app.data.publish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStorePublisherTest {

    @Test
    fun `maps the known audio extensions to their media types`() {
        assertEquals("audio/mp4", mimeTypeOf("m4a"))
        assertEquals("audio/mp4", mimeTypeOf("M4A"))
        assertEquals("audio/mpeg", mimeTypeOf("mp3"))
        assertEquals("audio/webm", mimeTypeOf("webm"))
        assertEquals("audio/opus", mimeTypeOf("opus"))
        assertEquals("audio/flac", mimeTypeOf("flac"))
    }

    @Test
    fun `falls back to a generic audio type for an unknown extension`() {
        val type = mimeTypeOf("xyz")

        assertTrue(type.startsWith("audio/"))
    }

    @Test
    fun `maps the known video extensions to their media types`() {
        assertEquals("video/mp4", videoMimeTypeOf("mp4"))
        assertEquals("video/mp4", videoMimeTypeOf("MP4"))
        assertEquals("video/webm", videoMimeTypeOf("webm"))
        assertEquals("video/x-matroska", videoMimeTypeOf("mkv"))
        assertEquals("video/quicktime", videoMimeTypeOf("mov"))
    }

    @Test
    fun `falls back to a generic video type for an unknown extension`() {
        val type = videoMimeTypeOf("xyz")

        assertTrue(type.startsWith("video/"))
    }
}
