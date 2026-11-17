package com.musiclea.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryArtTest {

    @Test
    fun `addresses the art of the album`() {
        assertEquals(
            "content://media/external/audio/albumart/42",
            albumArtUrl(42L),
        )
    }

    @Test
    fun `shows nothing when the device reported no album`() {
        assertNull(albumArtUrl(null))
    }
}
