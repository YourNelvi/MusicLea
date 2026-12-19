package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.EngineAuthOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlaylistReadingTest {

    @Test
    fun `a playlist page is a playlist link`() {
        assertTrue(isPlaylistLink("https://www.youtube.com/playlist?list=PL123"))
        assertTrue(isPlaylistLink("https://music.youtube.com/playlist?list=PL123"))
        assertTrue(isPlaylistLink("https://m.youtube.com/playlist/?list=PL123"))
        assertTrue(isPlaylistLink("https://music.youtube.com/browse/MPREb_123456"))
    }

    @Test
    fun `a song that was found in a playlist is still one song`() {
        assertFalse(isPlaylistLink("https://www.youtube.com/watch?v=abc123&list=PL123"))
    }

    @Test
    fun `a link outside the source is not a playlist`() {
        assertFalse(isPlaylistLink("https://example.com/playlist?list=PL123"))
        assertFalse(isPlaylistLink("not a link"))
    }

    @Test
    fun `the listing asks for the fields an entry needs and never downloads`() {
        val arguments = playlistArguments(auth = EngineAuthOptions(null))
        val flags = arguments.map { it.first }

        assertTrue(flags.contains("--flat-playlist"))
        assertTrue(flags.contains("--print"))
        assertFalse(flags.contains("--cookies"))
        assertTrue(arguments.first { it.first == "--print" }.second.orEmpty().contains("%(id)s"))
    }

    @Test
    fun `the listing reads the cookie file when there is one`() {
        val cookies = File("session.txt")

        val arguments = playlistArguments(EngineAuthOptions(cookies))

        assertEquals(cookies.absolutePath, arguments.first { it.first == "--cookies" }.second)
    }

    @Test
    fun `the listing passes playlist-end only when a limit is given`() {
        val unlimited = playlistArguments(EngineAuthOptions(null))
        assertFalse(unlimited.any { it.first == "--playlist-end" })

        val limited = playlistArguments(EngineAuthOptions(null), maxEntries = 25)
        assertEquals("25", limited.first { it.first == "--playlist-end" }.second)
    }

    @Test
    fun `the printed lines become the playlist in play order`() {
        val output = listOf(
            row(1, "aaa", "First", "Artist", "120", "Mixtape"),
            row(2, "bbb", "Second", "Artist", "180", "Mixtape"),
        ).joinToString("\n")

        val playlist = buildResolvedPlaylist(output)

        assertEquals("Mixtape", playlist.title)
        assertEquals(listOf(1, 2), playlist.entries.map { it.index })
        assertEquals(listOf("aaa", "bbb"), playlist.entries.map { it.sourceId })
        assertEquals(120_000L, playlist.entries.first().durationMs)
    }

    @Test
    fun `a field the source reports as missing is treated as unknown`() {
        val row = row(1, "aaa", "First", "NA", "NA", "NA")
        val playlist = buildResolvedPlaylist(row)

        assertNull(playlist.title)
        assertNull(playlist.entries.single().artist)
        assertNull(playlist.entries.single().durationMs)
    }

    @Test
    fun `an entry the source leaves without a position keeps its place in the list`() {
        val output = listOf(
            row(index = null, id = "aaa", title = "First"),
            row(index = null, id = "bbb", title = "Second"),
        ).joinToString("\n")

        val playlist = buildResolvedPlaylist(output)

        assertEquals(listOf(1, 2), playlist.entries.map { it.index })
    }

    @Test
    fun `an entry without an identifier is dropped instead of becoming a row that fails`() {
        val output = listOf(
            row(1, "aaa", "First"),
            row(2, null, "Broken"),
        ).joinToString("\n")

        val playlist = buildResolvedPlaylist(output)

        assertEquals(listOf("aaa"), playlist.entries.map { it.sourceId })
    }

    @Test
    fun `an entry without a link is rebuilt from its identifier`() {
        val playlist = buildResolvedPlaylist(row(1, "abc123", "First", url = "NA"))

        assertEquals("https://www.youtube.com/watch?v=abc123", playlist.entries.single().url)
    }

    @Test
    fun `a title that holds the field separator still arrives whole in one line`() {
        val row = row(1, "aaa", "First | Second", url = "https://www.youtube.com/watch?v=aaa")

        val playlist = buildResolvedPlaylist(row)

        assertEquals("First | Second", playlist.entries.single().title)
    }

    @Test
    fun `blank lines between entries are ignored`() {
        val output = "\n" + row(1, "aaa", "First") + "\n\n"

        val playlist = buildResolvedPlaylist(output)

        assertEquals(1, playlist.entries.size)
    }

    @Test
    fun `an empty listing is an empty playlist`() {
        val playlist = buildResolvedPlaylist("")

        assertNull(playlist.title)
        assertTrue(playlist.entries.isEmpty())
    }

    private fun row(
        index: Int?,
        id: String?,
        title: String,
        uploader: String = "Artist",
        duration: String = "60",
        playlistTitle: String = "Mixtape",
        url: String = "https://www.youtube.com/watch?v=${id.orEmpty()}",
    ): String = listOf(
        index?.toString() ?: "NA",
        id ?: "NA",
        title,
        uploader,
        duration,
        playlistTitle,
        url,
    ).joinToString("\u001F")
}
