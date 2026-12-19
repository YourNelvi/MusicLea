package com.musiclea.app.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins how a download names the quality it was produced with.
 *
 * The label is stored with the attempt, so it has to say what the file really is: the container
 * and the ceiling for sound, the resolution and the container for a picture.
 */
class DownloadQualityTest {

    @Test
    fun `an audio download names its container and its ceiling`() {
        assertEquals("Opus · Auto", downloadQualityLabel(DownloadOptions()))
        assertEquals(
            "M4A · 128 kbps",
            downloadQualityLabel(DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.Q128)),
        )
        assertEquals(
            "Opus · 96 kbps",
            downloadQualityLabel(DownloadOptions(quality = AudioQuality.Q96)),
        )
        assertEquals(
            "M4A · 192 kbps",
            downloadQualityLabel(DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.Q192)),
        )
    }

    @Test
    fun `a video download names the resolution and the container that were pinned`() {
        val options = DownloadOptions(
            outputType = OutputType.VIDEO,
            videoQuality = VideoQuality(
                formatId = "137",
                height = 1080,
                container = "mp4",
                hasVideo = true,
                hasAudio = false,
                sizeBytes = null,
            ),
        )

        assertEquals("1080p · MP4", downloadQualityLabel(options))
    }

    @Test
    fun `a video download without a resolution names its container alone`() {
        val options = DownloadOptions(
            outputType = OutputType.VIDEO,
            videoQuality = VideoQuality(
                formatId = "22",
                height = null,
                container = "mp4",
                hasVideo = true,
                hasAudio = false,
                sizeBytes = null,
            ),
        )

        assertEquals("MP4", downloadQualityLabel(options))
    }

    @Test
    fun `a video download without a pinned quality names the ceiling it chose under`() {
        assertEquals(
            "Mejor hasta 1080p",
            downloadQualityLabel(DownloadOptions(outputType = OutputType.VIDEO)),
        )
        assertEquals(
            "Mejor hasta 720p",
            downloadQualityLabel(
                DownloadOptions(outputType = OutputType.VIDEO, resolutionCap = ResolutionCap.P720),
            ),
        )
    }

    @Test
    fun `detected video quality formats actual height and container`() {
        assertEquals("1080p · MP4", detectedVideoQualityLabel(1080, "mp4"))
        assertEquals("MP4", detectedVideoQualityLabel(null, "mp4"))
    }

    @Test
    fun `detected audio quality formats actual bitrate and container`() {
        assertEquals("Opus · 134 kbps", detectedAudioQualityLabel(134, "opus"))
        assertEquals("M4A · 128 kbps", detectedAudioQualityLabel(128, "m4a"))
        assertEquals("Opus", detectedAudioQualityLabel(null, "opus"))
    }
}
