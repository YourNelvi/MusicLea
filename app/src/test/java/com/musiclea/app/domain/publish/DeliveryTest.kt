package com.musiclea.app.domain.publish

import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.OutputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryTest {

    @Test
    fun `the default name carries the title and the artist`() {
        assertEquals(
            "Song - Artist.m4a",
            deliveryName(NamePattern.TITLE_ARTIST, "Song", "Artist", null, "m4a"),
        )
    }

    @Test
    fun `keeps the name clean when the source reports no artist`() {
        assertEquals("Song.m4a", deliveryName(NamePattern.TITLE_ARTIST, "Song", null, null, "m4a"))
        assertEquals("Song.m4a", deliveryName(NamePattern.TITLE_ARTIST, "Song", "   ", null, "m4a"))
    }

    @Test
    fun `the title alone is an available name`() {
        assertEquals("Song.m4a", deliveryName(NamePattern.TITLE, "Song", "Artist", 7, "m4a"))
    }

    @Test
    fun `the index pattern pads the number so a folder view sorts correctly`() {
        assertEquals(
            "07 - Song.opus",
            deliveryName(NamePattern.INDEX_TITLE, "Song", "Artist", 7, "opus"),
        )
        assertEquals(
            "12 - Song.opus",
            deliveryName(NamePattern.INDEX_TITLE, "Song", "Artist", 12, "opus"),
        )
    }

    @Test
    fun `the index pattern keeps the title when the source has no number`() {
        assertEquals("Song.opus", deliveryName(NamePattern.INDEX_TITLE, "Song", "Artist", null, "opus"))
        assertEquals("Song.opus", deliveryName(NamePattern.INDEX_TITLE, "Song", "Artist", 0, "opus"))
    }

    @Test
    fun `replaces the characters a file name cannot hold`() {
        assertEquals(
            "AC_DC_ Back in Black.mp3",
            deliveryName(NamePattern.TITLE_ARTIST, "AC/DC: Back in Black", null, null, "mp3"),
        )
        assertEquals(
            "Back in Black - AC_DC_.mp3",
            deliveryName(NamePattern.TITLE_ARTIST, "Back in Black", "AC/DC:", null, "mp3"),
        )
    }

    @Test
    fun `keeps the punctuation a file name can hold`() {
        assertEquals(
            "Lo-Fi - Live (Remaster).mp3",
            deliveryName(NamePattern.TITLE_ARTIST, "Lo-Fi - Live (Remaster)", null, null, "mp3"),
        )
    }

    @Test
    fun `replaces the control characters a file name cannot hold`() {
        assertEquals("Song_2024.mp3", deliveryName(NamePattern.TITLE_ARTIST, "Song\u00072024", null, null, "mp3"))
    }

    @Test
    fun `falls back to a name when the title is empty`() {
        assertEquals("Unknown.mp3", deliveryName(NamePattern.TITLE_ARTIST, "   ", null, null, "mp3"))
    }

    @Test
    fun `omits the extension when there is none`() {
        assertEquals("Song", deliveryName(NamePattern.TITLE_ARTIST, "Song", null, null, ""))
    }

    @Test
    fun `the flat layout rests every file under the app folder`() {
        assertEquals(
            "Music/SoundReel/",
            deliveryFolder(FolderLayout.FLAT, "Artist", "Album", "Mix"),
        )
    }

    @Test
    fun `the artist layout adds a folder named after the artist`() {
        assertEquals(
            "Music/SoundReel/Artist/",
            deliveryFolder(FolderLayout.ARTIST, "Artist", "Album", "Mix"),
        )
    }

    @Test
    fun `the album layout nests the album under the artist`() {
        assertEquals(
            "Music/SoundReel/Artist/Album/",
            deliveryFolder(FolderLayout.ARTIST_ALBUM, "Artist", "Album", "Mix"),
        )
    }

    @Test
    fun `the playlist layout names the folder after the playlist`() {
        assertEquals(
            "Music/SoundReel/Mix/",
            deliveryFolder(FolderLayout.PLAYLIST, "Artist", "Album", "Mix"),
        )
    }

    @Test
    fun `a level the source never filled collapses instead of inventing a folder`() {
        assertEquals("Music/SoundReel/", deliveryFolder(FolderLayout.ARTIST, null, "Album", null))
        assertEquals(
            "Music/SoundReel/Artist/",
            deliveryFolder(FolderLayout.ARTIST_ALBUM, "Artist", null, null),
        )
        assertEquals("Music/SoundReel/", deliveryFolder(FolderLayout.PLAYLIST, null, null, null))
    }

    @Test
    fun `a folder level loses the characters a path cannot hold`() {
        assertEquals(
            "Music/SoundReel/AC_DC_/",
            deliveryFolder(FolderLayout.ARTIST, "AC/DC:", null, null),
        )
    }

    @Test
    fun `a video rests under the movies collection, never the music one`() {
        assertEquals(
            "Movies/SoundReel/",
            deliveryFolder(FolderLayout.FLAT, "Artist", "Album", "Mix", OutputType.VIDEO),
        )
        assertEquals(
            "Movies/SoundReel/Artist/",
            deliveryFolder(FolderLayout.ARTIST, "Artist", "Album", "Mix", OutputType.VIDEO),
        )
    }

    @Test
    fun `a level made only of dots is not a way out of the collection`() {
        assertEquals("Music/SoundReel/", deliveryFolder(FolderLayout.ARTIST, "..", null, null))
        assertEquals("Music/SoundReel/", deliveryFolder(FolderLayout.PLAYLIST, null, null, " - "))
    }

    @Test
    fun `customRoot overrides default collection root for audio and video`() {
        assertEquals(
            "Music/Favoritas/Artist/",
            deliveryFolder(FolderLayout.ARTIST, "Artist", null, null, OutputType.AUDIO, "Music/Favoritas"),
        )
        assertEquals(
            "Download/Clips/",
            deliveryFolder(FolderLayout.FLAT, null, null, null, OutputType.VIDEO, "/Download/Clips/"),
        )
    }

    @Test
    fun `relativePathFromTreeUri and isValidMediaFolder validate saf paths`() {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FMiMusica"
        assertEquals("Music/MiMusica", relativePathFromTreeUri(uri))
        assertTrue(isValidMediaFolder("Music/MiMusica", OutputType.AUDIO))
        assertTrue(isValidMediaFolder("Download", OutputType.AUDIO))
        assertFalse(isValidMediaFolder("Movies/Clips", OutputType.AUDIO))
        assertTrue(isValidMediaFolder("Movies/Clips", OutputType.VIDEO))
        assertTrue(isValidMediaFolder("DCIM/Camera", OutputType.VIDEO))
        assertFalse(isValidMediaFolder("Music/MiMusica", OutputType.VIDEO))
    }
}
