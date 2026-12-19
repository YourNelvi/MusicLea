package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VideoPlanTest {

    @Test
    fun `a stream that already carries both tracks is asked for as it is`() {
        val plan = videoPlan(videoOptions(quality = quality("18", height = 360, hasAudio = true)))

        assertEquals("18", plan.formatSelector)
        assertFalse(plan.mergesTracks)
        assertNull(plan.container)
    }

    @Test
    fun `a video only stream is merged with the best audio`() {
        val plan = videoPlan(videoOptions(quality = quality("137", height = 1080, hasAudio = false)))

        assertEquals("137+bestaudio", plan.formatSelector)
        assertTrue(plan.mergesTracks)
        assertEquals("mp4", plan.container)
    }

    @Test
    fun `the merged container is the one the chosen stream already uses`() {
        val plan = videoPlan(
            videoOptions(quality = quality("399", height = 1080, hasAudio = false, container = "webm")),
        )

        assertEquals("webm", plan.container)
    }

    @Test
    fun `without a chosen quality the ceiling decides`() {
        val plan = videoPlan(videoOptions(resolutionCap = ResolutionCap.P720))

        assertTrue(
            "the plan does not ask for the best video under the ceiling: ${plan.formatSelector}",
            plan.formatSelector.startsWith("bestvideo[height<=720]+bestaudio"),
        )
        assertTrue(plan.mergesTracks)
    }

    @Test
    fun `without a chosen quality the best whole file is asked for when the source has no separate video`() {
        val plan = videoPlan(videoOptions(resolutionCap = ResolutionCap.P720))

        // A source that only sends one file with the picture and the sound together (a Pinterest
        // video pin, for one) has no video-only stream to pick, and asking for one alone fails
        // with "Requested format is not available". The whole file under the same ceiling is the
        // second choice.
        assertEquals(
            "bestvideo[height<=720]+bestaudio/best[height<=720]",
            plan.formatSelector,
        )
    }

    @Test
    fun `the video request never asks for the audio extractor`() {
        val arguments = videoArguments(videoOptions(quality = quality("137", height = 1080, hasAudio = false)))

        assertFalse(arguments.any { it.first == "--extract-audio" })
        assertFalse(arguments.any { it.first == "--audio-format" })
        assertFalse(arguments.any { it.first == "--audio-quality" })
    }

    @Test
    fun `a merged video names the container it is merged into`() {
        val arguments = videoArguments(videoOptions(quality = quality("137", height = 1080, hasAudio = false)))

        assertEquals("mp4", arguments.first { it.first == "--merge-output-format" }.second)
    }

    @Test
    fun `a video that already carries both tracks is not merged`() {
        val arguments = videoArguments(videoOptions(quality = quality("18", height = 360, hasAudio = true)))

        assertFalse(arguments.any { it.first == "--merge-output-format" })
    }

    @Test
    fun `the video cover is not cropped to a square`() {
        val arguments = videoArguments(videoOptions(quality = quality("18", height = 360, hasAudio = true)))

        assertFalse(
            arguments.any {
                it.first == "--ppa" && it.second?.contains("crop=ih:ih") == true
            },
        )
    }

    @Test
    fun `the video request keeps the source id as the file name`() {
        val destination = createTempDirectory()

        val output = videoArguments(videoOptions(quality = quality("18", height = 360, hasAudio = true)), destination)
            .first { it.first == "--output" }
            .second
            .orEmpty()

        assertTrue(output.startsWith(destination.absolutePath))
        assertTrue(output.endsWith("%(id)s.%(ext)s"))
    }

    @Test
    fun `bandwidth limit adds limit-rate only when not unlimited`() {
        val unlimited = videoArguments(videoOptions())
        assertFalse(unlimited.any { it.first == "--limit-rate" })

        val limited = videoArguments(
            videoOptions().copy(bandwidthLimit = com.musiclea.app.domain.engine.BandwidthLimit.MB_1),
        )
        assertEquals("1M", limited.first { it.first == "--limit-rate" }.second)
    }

    @Test
    fun `a requested subtitle language is written and embedded in the video`() {
        val arguments = videoArguments(
            videoOptions(quality = quality("18", height = 360, hasAudio = true))
                .copy(subtitleLanguage = "es"),
        )

        assertTrue(arguments.contains("--write-subs" to null))
        assertTrue(arguments.contains("--write-auto-subs" to null))
        assertTrue(arguments.contains("--embed-subs" to null))
        assertEquals("es", arguments.first { it.first == "--sub-langs" }.second)
    }

    @Test
    fun `no subtitles are asked for when none was picked`() {
        val arguments = videoArguments(videoOptions(quality = quality("18", height = 360, hasAudio = true)))

        assertFalse(arguments.any { it.first in SUBTITLE_ARGUMENTS })
    }

    @Test
    fun `subtitles stay off when the setting does not allow them`() {
        val arguments = videoArguments(
            videoOptions(quality = quality("18", height = 360, hasAudio = true))
                .copy(subtitleLanguage = "es", downloadSubtitles = false),
        )

        assertFalse(arguments.any { it.first in SUBTITLE_ARGUMENTS })
    }

    @Test
    fun `the qualities the engine reported become the choices, best first`() {
        val qualities = buildVideoQualities(
            listOf(
                RawFormat(
                    formatId = "140",
                    videoCodec = "none",
                    audioCodec = "mp4a.40.2",
                    bitrateKbps = 128,
                ),
                RawFormat(
                    formatId = "137",
                    videoCodec = "avc1.640028",
                    audioCodec = "none",
                    bitrateKbps = 4000,
                    extension = "mp4",
                    height = 1080,
                    fileSizeBytes = 34_000_000L,
                ),
                RawFormat(
                    formatId = "18",
                    videoCodec = "avc1.42001E",
                    audioCodec = "mp4a.40.2",
                    bitrateKbps = 96,
                    extension = "mp4",
                    height = 360,
                ),
            ),
        )

        assertEquals(listOf("137", "18"), qualities.map { it.formatId })
        assertEquals(listOf(1080, 360), qualities.map { it.height })
        assertEquals("1080p", qualities.first().label)
        assertEquals(34_000_000L, qualities.first().sizeBytes)
        assertFalse(qualities.first().isCombined)
        assertTrue(qualities.last().isCombined)
    }

    @Test
    fun `a source that reports no formats leaves no quality to pick`() {
        assertTrue(buildVideoQualities(null).isEmpty())
    }

    @Test
    fun `a stream without a format id is not a choice`() {
        val qualities = buildVideoQualities(
            listOf(RawFormat(formatId = null, videoCodec = "avc1", audioCodec = "none", bitrateKbps = 4000)),
        )

        assertTrue(qualities.isEmpty())
    }

    @Test
    fun `a stream without a resolution keeps its size and its container`() {
        val qualities = buildVideoQualities(
            listOf(
                RawFormat(
                    formatId = "sb0",
                    videoCodec = "vp9",
                    audioCodec = "none",
                    bitrateKbps = 100,
                    extension = "webm",
                    fileSizeBytes = 1_000L,
                ),
            ),
        )

        val quality = qualities.single()
        assertNull(quality.height)
        assertEquals("webm", quality.container)
        assertEquals(1_000L, quality.sizeBytes)
    }

    private fun videoOptions(
        quality: VideoQuality? = null,
        resolutionCap: ResolutionCap = ResolutionCap.P1080,
    ): DownloadOptions = DownloadOptions(
        outputType = OutputType.VIDEO,
        videoQuality = quality,
        resolutionCap = resolutionCap,
    )

    private fun videoArguments(
        options: DownloadOptions,
        destination: File = createTempDirectory(),
    ): List<Pair<String, String?>> = videoDownloadArguments(
        plan = videoPlan(options),
        options = options,
        destination = destination,
        auth = EngineAuthOptions(null),
    )

    private fun quality(
        formatId: String,
        height: Int?,
        hasAudio: Boolean,
        container: String? = "mp4",
    ): VideoQuality = VideoQuality(
        formatId = formatId,
        height = height,
        container = container,
        hasVideo = true,
        hasAudio = hasAudio,
        sizeBytes = null,
    )

    private fun createTempDirectory(): File =
        File(System.getProperty("java.io.tmpdir"), "musiclea-video-${System.nanoTime()}")
            .apply { mkdirs() }

    private companion object {
        val SUBTITLE_ARGUMENTS = setOf("--write-subs", "--write-auto-subs", "--sub-langs", "--embed-subs")
    }
}
