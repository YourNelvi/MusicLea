package com.musiclea.app.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoQualityTest {

    @Test
    fun `the output type knows audio and video`() {
        assertEquals(
            setOf(OutputType.AUDIO, OutputType.VIDEO),
            OutputType.entries.toSet(),
        )
    }

    @Test
    fun `a quality above the ceiling is not offered`() {
        val qualities = listOf(
            quality("137", height = 2160),
            quality("136", height = 1080),
            quality("135", height = 720),
        )

        val offered = selectVideoQualities(qualities, ResolutionCap.P1080)

        assertEquals(listOf("136", "135"), offered.map { it.formatId })
    }

    @Test
    fun `the highest quality under the ceiling comes first`() {
        val qualities = listOf(
            quality("135", height = 720),
            quality("136", height = 1080),
        )

        val offered = selectVideoQualities(qualities, ResolutionCap.P1080)

        assertEquals("136", defaultVideoQuality(qualities, ResolutionCap.P1080)?.formatId)
        assertEquals("136", offered.first().formatId)
    }

    @Test
    fun `a link that only offers more than the ceiling still gets a choice`() {
        val qualities = listOf(
            quality("137", height = 2160),
            quality("299", height = 1440),
        )

        val offered = selectVideoQualities(qualities, ResolutionCap.P1080)

        assertEquals(listOf("299"), offered.map { it.formatId })
    }

    @Test
    fun `a stream without video is not a video quality`() {
        val qualities = listOf(
            quality("140", height = null, hasVideo = false, hasAudio = true),
            quality("136", height = 1080),
        )

        val offered = selectVideoQualities(qualities, ResolutionCap.P1080)

        assertEquals(listOf("136"), offered.map { it.formatId })
    }

    @Test
    fun `a quality without a resolution is offered last`() {
        val qualities = listOf(
            quality("unknown", height = null),
            quality("136", height = 1080),
        )

        val offered = selectVideoQualities(qualities, ResolutionCap.P1080)

        assertEquals(listOf("136", "unknown"), offered.map { it.formatId })
    }

    @Test
    fun `the label says the resolution`() {
        assertEquals("1080p", quality("136", height = 1080).label)
        assertEquals("MP4", quality("other", height = null, container = "mp4").label)
    }

    @Test
    fun `a combined stream is told apart from a video only one`() {
        assertTrue(quality("136", height = 1080, hasVideo = true, hasAudio = true).isCombined)
        assertFalse(quality("299", height = 1080, hasVideo = true, hasAudio = false).isCombined)
    }

    private fun quality(
        formatId: String,
        height: Int?,
        container: String? = "mp4",
        hasVideo: Boolean = true,
        hasAudio: Boolean = true,
    ): VideoQuality = VideoQuality(
        formatId = formatId,
        height = height,
        container = container,
        hasVideo = hasVideo,
        hasAudio = hasAudio,
        sizeBytes = null,
    )
}
