package com.musiclea.app.data.lyrics

import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.lyrics.LyricsResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LrcLibClientTest {

    @Test
    fun `parses get response and ignores instrumental tracks`() {
        val json = """
            {
              "trackName": "Song A",
              "artistName": "Artist A",
              "instrumental": false,
              "syncedLyrics": "[00:01.00] Line 1",
              "plainLyrics": "Line 1"
            }
        """.trimIndent()
        val result = LrcLibClient.parseGetResponse(json)
        assertNotNull(result)
        assertEquals("[00:01.00] Line 1", result?.pick(LyricsMode.SYNCED))
        assertEquals("Line 1", result?.pick(LyricsMode.PLAIN))

        val instrumentalJson = """
            {
              "trackName": "Beat",
              "instrumental": true,
              "plainLyrics": "Instrumental"
            }
        """.trimIndent()
        assertNull(LrcLibClient.parseGetResponse(instrumentalJson))
    }

    @Test
    fun `search response picks closest duration match`() {
        val json = """
            [
              {
                "trackName": "Song",
                "artistName": "Artist",
                "duration": 120,
                "syncedLyrics": "[00:01.00] Short",
                "plainLyrics": "Short"
              },
              {
                "trackName": "Song",
                "artistName": "Artist",
                "duration": 212,
                "syncedLyrics": "[00:01.00] Exact",
                "plainLyrics": "Exact"
              }
            ]
        """.trimIndent()
        val result = LrcLibClient.parseSearchResponse(json, targetDurationSec = 210L)
        assertEquals("[00:01.00] Exact", result?.syncedLyrics)
    }

    @Test
    fun `lyrics mode falls back when preferred format is absent`() {
        val onlyPlain = LyricsResult(
            trackName = "Song",
            artistName = "Artist",
            syncedLyrics = null,
            plainLyrics = "Plain only",
        )
        assertEquals("Plain only", onlyPlain.pick(LyricsMode.SYNCED))
        assertEquals("Plain only", onlyPlain.pick(LyricsMode.PLAIN))
    }
}
