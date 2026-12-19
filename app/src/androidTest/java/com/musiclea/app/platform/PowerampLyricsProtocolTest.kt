package com.musiclea.app.platform

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PowerampLyricsProtocolTest {

    @Test
    fun parseRequestReadsPowerampExtras() {
        val intent = Intent(PowerampLyricsProtocol.ACTION_NEED_LYRICS).apply {
            putExtra(PowerampLyricsProtocol.EXTRA_REAL_ID, 42L)
            putExtra(PowerampLyricsProtocol.EXTRA_TITLE, "Midnight City")
            putExtra(PowerampLyricsProtocol.EXTRA_ARTIST, "M83")
            putExtra(PowerampLyricsProtocol.EXTRA_DURATION, 243)
        }

        val parsed = PowerampLyricsProtocol.parseRequest(intent)
        assertNotNull(parsed)
        assertEquals(42L, parsed?.realId)
        assertEquals("Midnight City", parsed?.title)
        assertEquals("M83", parsed?.artist)
        assertEquals(243_000L, parsed?.durationMs)
    }

    @Test
    fun buildResponseIntentTargetsPowerampAndIncludesLyrics() {
        val response = PowerampLyricsProtocol.buildResponseIntent(
            realId = 42L,
            lyrics = "[00:01.00] Waiting in a car",
            infoLine = "SoundReel · LRCLIB",
        )

        assertEquals(PowerampLyricsProtocol.ACTION_UPDATE_LYRICS, response.action)
        assertEquals(PowerampLyricsProtocol.POWERAMP_PACKAGE, response.`package`)
        assertEquals(42L, response.getLongExtra(PowerampLyricsProtocol.EXTRA_ID, 0L))
        assertEquals("[00:01.00] Waiting in a car", response.getStringExtra(PowerampLyricsProtocol.EXTRA_LYRICS))
        assertEquals("SoundReel · LRCLIB", response.getStringExtra(PowerampLyricsProtocol.EXTRA_INFO_LINE))
    }

    @Test
    fun buildResponseIntentWithNullLyricsStopsPowerampSpinner() {
        val response = PowerampLyricsProtocol.buildResponseIntent(realId = 7L, lyrics = null)

        assertEquals(7L, response.getLongExtra(PowerampLyricsProtocol.EXTRA_ID, 0L))
        assertNull(response.getStringExtra(PowerampLyricsProtocol.EXTRA_LYRICS))
    }
}
