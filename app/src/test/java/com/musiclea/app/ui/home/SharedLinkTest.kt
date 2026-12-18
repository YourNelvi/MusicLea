package com.musiclea.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedLinkTest {

    @Test
    fun `the link is pulled out of the sentence another app shared`() {
        assertEquals(
            "https://youtu.be/abc",
            extractSharedLink("Mira esto https://youtu.be/abc ¡buenísimo!"),
        )
    }

    @Test
    fun `a link at the end of a sentence loses the sentence punctuation`() {
        assertEquals(
            "https://www.youtube.com/watch?v=jNQXAC9IVRw",
            extractSharedLink("Listen: https://www.youtube.com/watch?v=jNQXAC9IVRw."),
        )
        assertEquals(
            "https://youtu.be/abc",
            extractSharedLink("(https://youtu.be/abc)"),
        )
    }

    @Test
    fun `the first link wins when the text holds more than one`() {
        assertEquals(
            "https://youtu.be/first",
            extractSharedLink("https://youtu.be/first and https://youtu.be/second"),
        )
    }

    @Test
    fun `query parameters stay part of the link`() {
        assertEquals(
            "https://www.youtube.com/watch?v=a&t=10s",
            extractSharedLink("https://www.youtube.com/watch?v=a&t=10s"),
        )
    }

    @Test
    fun `plain http is accepted too`() {
        assertEquals("http://example.com/clip", extractSharedLink("http://example.com/clip"))
    }

    @Test
    fun `text without an http link answers nothing`() {
        assertNull(extractSharedLink(null))
        assertNull(extractSharedLink(""))
        assertNull(extractSharedLink("   "))
        assertNull(extractSharedLink("a song I like"))
    }

    @Test
    fun `other schemes are never extracted`() {
        assertNull(extractSharedLink("file:///etc/passwd"))
        assertNull(extractSharedLink("javascript:alert(1)"))
        assertNull(extractSharedLink("content://media/external/audio/media/1"))
        assertNull(extractSharedLink("intent://scan/#Intent;scheme=zxing;end"))
    }

    @Test
    fun `a bare scheme is not a link`() {
        assertNull(extractSharedLink("https://"))
        assertNull(extractSharedLink("https:// ..."))
    }

    @Test
    fun `an html-wrapped link stops before quotes and tags`() {
        assertEquals(
            "https://www.facebook.com/share/r/1A27RnvUdP/",
            extractSharedLink("""<a href="https://www.facebook.com/share/r/1A27RnvUdP/">Watch reel</a>"""),
        )
    }

    @Test
    fun `candidate extraction falls back to later fields when the first has no link`() {
        assertEquals(
            "https://www.instagram.com/reel/Df76ZRDq6W7/",
            extractSharedLinkFromCandidates(
                listOf(
                    null,
                    "Check out this reel!",
                    "https://www.instagram.com/reel/Df76ZRDq6W7/",
                ),
            ),
        )
    }

    @Test
    fun `text share mime types accept charset parameters and html`() {
        assertTrue(isTextShareMimeType("text/plain"))
        assertTrue(isTextShareMimeType("text/plain; charset=utf-8"))
        assertTrue(isTextShareMimeType("text/html"))
        assertTrue(isTextShareMimeType("TEXT/PLAIN"))
        assertTrue(isTextShareMimeType(null))
        assertFalse(isTextShareMimeType("image/jpeg"))
        assertFalse(isTextShareMimeType("video/mp4"))
    }
}
