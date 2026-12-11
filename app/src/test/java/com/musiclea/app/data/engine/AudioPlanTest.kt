package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPlanTest {

    @Test
    fun `opus is moved into a container the system indexes`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.AUTO))

        assertEquals("bestaudio[acodec^=opus]/bestaudio/best", plan.formatSelector)
        assertEquals("opus", plan.container)
        assertEquals("0", plan.containerQuality)
    }

    @Test
    fun `m4a is extracted so the delivered file is always audio`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.AUTO))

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
                plan.container in setOf("opus", "m4a"),
            )
        }
    }

    @Test
    fun `the two small profiles ask the encoder for less than the source sends`() {
        val q96 = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.Q96))
        val q128 = audioPlan(DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.Q128))

        assertEquals("96K", q96.containerQuality)
        assertEquals("128K", q128.containerQuality)
    }

    @Test
    fun `profiles at or above the source ceiling copy the stream instead of encoding up`() {
        // YouTube never sends more than about 142 kbps of Opus, so 160 and 192 have nothing to
        // fill: asking the encoder for them would inflate the file without adding any detail.
        AudioQuality.entries
            .filter { it in setOf(AudioQuality.AUTO, AudioQuality.Q160, AudioQuality.Q192) }
            .forEach { quality ->
                AudioFormat.entries.forEach { format ->
                    val plan = audioPlan(DownloadOptions(format = format, quality = quality))

                    assertEquals("0", plan.containerQuality)
                }
            }
    }

    @Test
    fun `both formats carry the cover the source provides`() {
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.OPUS)).embedsCoverArt)
        assertTrue(audioPlan(DownloadOptions(format = AudioFormat.M4A)).embedsCoverArt)
    }

    @Test
    fun `turning the cover off leaves it out`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.OPUS, embedCover = false))

        assertFalse(plan.embedsCoverArt)
    }
}
