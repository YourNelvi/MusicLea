package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.acceptsQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPlanTest {

    @Test
    fun `opus is moved into a container the system indexes`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.BEST))

        assertEquals("bestaudio[acodec^=opus]/bestaudio/best", plan.formatSelector)
        assertEquals("opus", plan.container)
        assertEquals("0", plan.containerQuality)
    }

    @Test
    fun `m4a is extracted so the delivered file is always audio`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.BEST))

        assertEquals("bestaudio[acodec^=mp4a]/bestaudio/best", plan.formatSelector)
        assertEquals("m4a", plan.container)
        assertEquals("0", plan.containerQuality)
    }

    @Test
    fun `every format delivers an audio container`() {
        // The selector falls back to `best`, which can be a muxed video, so no format may skip
        // extraction: the file that reaches the collection must be audio in every case.
        AudioFormat.entries.forEach { format ->
            val plan = audioPlan(DownloadOptions(format = format))

            assertTrue(
                "$format must name an audio container",
                plan.container in setOf("opus", "m4a", "mp3", "flac"),
            )
        }
    }

    @Test
    fun `a quality ceiling applies to the formats the source streams`() {
        val opusHigh = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.HIGH))
        val opusMedium = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.MEDIUM))
        val m4aHigh = audioPlan(DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.HIGH))

        assertEquals("bestaudio[acodec^=opus][abr<=160]/bestaudio/best", opusHigh.formatSelector)
        assertEquals("bestaudio[acodec^=opus][abr<=96]/bestaudio/best", opusMedium.formatSelector)
        assertEquals("bestaudio[acodec^=mp4a][abr<=160]/bestaudio/best", m4aHigh.formatSelector)
    }

    @Test
    fun `a ceiling also limits the fallback when the audio has to be encoded`() {
        val high = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.HIGH))
        val medium = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.MEDIUM))

        assertEquals("160K", high.containerQuality)
        assertEquals("96K", medium.containerQuality)
    }

    @Test
    fun `mp3 is converted and keeps the requested ceiling`() {
        val best = audioPlan(DownloadOptions(format = AudioFormat.MP3, quality = AudioQuality.BEST))
        val high = audioPlan(DownloadOptions(format = AudioFormat.MP3, quality = AudioQuality.HIGH))
        val medium = audioPlan(DownloadOptions(format = AudioFormat.MP3, quality = AudioQuality.MEDIUM))

        assertEquals("bestaudio/best", best.formatSelector)
        assertEquals("mp3", best.container)
        assertEquals("0", best.containerQuality)
        assertEquals("160K", high.containerQuality)
        assertEquals("96K", medium.containerQuality)
    }

    @Test
    fun `flac is converted without a bitrate`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.FLAC, quality = AudioQuality.MEDIUM))

        assertEquals("bestaudio/best", plan.formatSelector)
        assertEquals("flac", plan.container)
        assertEquals("0", plan.containerQuality)
    }

    @Test
    fun `cover art is embedded in every container the runtime can tag`() {
        // The runtime ships mutagen, which writes the Ogg Opus picture tag, so no format is left
        // without a cover while the others have one.
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.OPUS)).embedsCoverArt)
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.M4A)).embedsCoverArt)
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.MP3)).embedsCoverArt)
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.FLAC)).embedsCoverArt)
    }

    @Test
    fun `the quality choice only applies to formats that lose something`() {
        assertTrue(AudioFormat.OPUS.acceptsQuality)
        assertTrue(AudioFormat.M4A.acceptsQuality)
        assertTrue(AudioFormat.MP3.acceptsQuality)
        assertFalse(AudioFormat.FLAC.acceptsQuality)
    }
}
