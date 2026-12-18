package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.OutputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class YtDlpDownloadEngineTest {

    @Test
    fun `falls back to the url when the source reports nothing`() {
        val resolved = buildResolvedSource(
            id = null,
            displayId = null,
            title = null,
            fullTitle = null,
            uploader = null,
            durationSeconds = 0,
            thumbnail = null,
            fallbackUrl = "https://example.com/watch",
        )

        assertEquals("https://example.com/watch", resolved.sourceId)
        assertEquals("https://example.com/watch", resolved.title)
        assertNull(resolved.artist)
        assertNull(resolved.durationMs)
        assertNull(resolved.thumbnailUrl)
    }

    @Test
    fun `prefers the title over the full title and the id over the display id`() {
        val resolved = buildResolvedSource(
            id = "abc123",
            displayId = "xyz",
            title = "Song",
            fullTitle = "Song (Official Video)",
            uploader = "Artist",
            durationSeconds = 210,
            thumbnail = "https://example.com/cover.jpg",
            fallbackUrl = "https://example.com/watch",
        )

        assertEquals("abc123", resolved.sourceId)
        assertEquals("Song", resolved.title)
        assertEquals("Artist", resolved.artist)
        assertEquals(210_000L, resolved.durationMs)
        assertEquals("https://example.com/cover.jpg", resolved.thumbnailUrl)
    }

    @Test
    fun `uses the display id and the full title when the preferred ones are blank`() {
        val resolved = buildResolvedSource(
            id = "  ",
            displayId = "xyz",
            title = "",
            fullTitle = "Song (Official Video)",
            uploader = "   ",
            durationSeconds = -5,
            thumbnail = "",
            fallbackUrl = "https://example.com/watch",
        )

        assertEquals("xyz", resolved.sourceId)
        assertEquals("Song (Official Video)", resolved.title)
        assertNull(resolved.artist)
        assertNull(resolved.durationMs)
        assertNull(resolved.thumbnailUrl)
    }

    @Test
    fun `picks the finished file and ignores the partial ones`() {
        val directory = createTempDirectory()
        val partial = File(directory, "abc.m4a.part").apply { writeText("partial") }
        val temporary = File(directory, "abc.m4a.ytdl").apply { writeText("temp") }
        val finished = File(directory, "abc.m4a").apply { writeText("0123456789") }

        val selected = selectProducedFile(directory.listFiles())

        assertEquals(finished, selected)
        assertEquals(10L, selected?.length())
        partial.delete()
        temporary.delete()
        finished.delete()
        directory.delete()
    }

    @Test
    fun `reports no file when the directory holds nothing usable`() {
        val directory = createTempDirectory()
        File(directory, "abc.m4a.part").writeText("partial")

        assertNull(selectProducedFile(directory.listFiles()))

        directory.delete()
    }

    @Test
    fun `reports no file for an empty directory`() {
        val directory = createTempDirectory()

        assertNull(selectProducedFile(directory.listFiles()))

        directory.delete()
    }

    @Test
    fun `keeps the error line and drops the rest of the engine output`() {
        val message = describe(
            RuntimeException(
                "WARNING: [youtube] Falling back to generic extractor\n" +
                    "ERROR: Video unavailable. This video is private",
            ),
        )

        assertEquals("Video unavailable. This video is private", message)
    }

    @Test
    fun `falls back to the last line when the engine did not label the error`() {
        val message = describe(RuntimeException("some noise\nthe actual reason"))

        assertEquals("the actual reason", message)
    }

    @Test
    fun `never reports an empty reason`() {
        assertEquals("The download failed", describe(RuntimeException("   ")))
    }

    @Test
    fun `the imported cookies are handed to the engine`() {
        val jar = File(System.getProperty("java.io.tmpdir"), "musiclea-jar-cookies.txt")

        val arguments = downloadArguments(audioPlan(DownloadOptions()), DownloadOptions(), createTempDirectory(), EngineAuthOptions(jar))

        assertEquals("--cookies" to jar.absolutePath, arguments.first { it.first == "--cookies" })
    }

    @Test
    fun `a request without cookies stays anonymous`() {
        val arguments = downloadArguments(audioPlan(DownloadOptions()), DownloadOptions(), createTempDirectory(), EngineAuthOptions(null))

        assertFalse(arguments.any { it.first == "--cookies" })
    }

    @Test
    fun `the audio request ignores a subtitle language`() {
        val options = DownloadOptions(outputType = OutputType.AUDIO, subtitleLanguage = "es")

        val arguments = downloadArguments(
            audioPlan(options),
            options,
            createTempDirectory(),
            EngineAuthOptions(null),
        )

        assertFalse(
            arguments.any {
                it.first in setOf("--write-subs", "--write-auto-subs", "--sub-langs", "--embed-subs")
            },
        )
    }

    @Test
    fun `the preview reads the cookies too`() {
        val jar = File(System.getProperty("java.io.tmpdir"), "musiclea-jar-cookies.txt")

        val arguments = resolveArguments(EngineAuthOptions(jar))

        assertEquals("--cookies" to jar.absolutePath, arguments.first { it.first == "--cookies" })
    }

    @Test
    fun `the preview is anonymous without cookies`() {
        assertFalse(resolveArguments(EngineAuthOptions(null)).any { it.first == "--cookies" })
    }

    @Test
    fun `every engine request passes the bundled quickjs runtime`() {
        val options = DownloadOptions()
        val destination = createTempDirectory()
        val auth = EngineAuthOptions(null)

        assertTrue(resolveArguments(auth).contains("--js-runtime" to "quickjs"))
        assertTrue(downloadArguments(audioPlan(options), options, destination, auth).contains("--js-runtime" to "quickjs"))
        assertTrue(videoDownloadArguments(videoPlan(options), options, destination, auth).contains("--js-runtime" to "quickjs"))
        assertTrue(listSubtitlesArguments(auth).contains("--js-runtime" to "quickjs"))
        assertTrue(playlistArguments(auth).contains("--js-runtime" to "quickjs"))
    }

    @Test
    fun `a link receives only its own service jar`() {
        val store = FakeCookieStore()
        val youtube = File(System.getProperty("java.io.tmpdir"), "musiclea-youtube.jar")
        val music = File(System.getProperty("java.io.tmpdir"), "musiclea-ytmusic.jar")
        store.files[CookieStoreId.YOUTUBE] = youtube
        store.files[CookieStoreId.YOUTUBE_MUSIC] = music

        assertEquals(music, cookieFileFor("https://music.youtube.com/watch?v=1", store))
        assertEquals(youtube, cookieFileFor("https://www.youtube.com/watch?v=1", store))
        assertNull(cookieFileFor("https://www.tiktok.com/@someone/video/1", store))
        assertNull(cookieFileFor("https://example.com/video", store))
    }

    @Test
    fun `the cover is cropped to a square when it is embedded`() {
        val arguments = downloadArguments(audioPlan(DownloadOptions()), DownloadOptions(), createTempDirectory(), EngineAuthOptions(null))

        assertTrue(
            arguments.any {
                it.first == "--ppa" && it.second == "ThumbnailsConvertor+ffmpeg_o:-vf crop=min(iw\\\\,ih):min(iw\\\\,ih)"
            },
        )
    }

    @Test
    fun `the cover crop asks for the side that fits the image`() {
        val arguments = downloadArguments(audioPlan(DownloadOptions()), DownloadOptions(), createTempDirectory(), EngineAuthOptions(null))

        val crop = arguments
            .first { it.first == "--ppa" && it.second?.startsWith("ThumbnailsConvertor") == true }
            .second
            .orEmpty()

        // A square bigger than the cover is not a crop, it is a refusal: FFmpeg answers with an
        // error and the download dies after the file was already there. A cover that is taller
        // than it is wide (a vertical video, a TikTok) needs the smaller side as the square.
        assertFalse(
            "the crop asks for a square of the cover's taller side: $crop",
            crop.contains("crop=ih:ih"),
        )
        // The engine's argument parser takes one layer of escaping off before FFmpeg sees the
        // filter, so the expression is read here with that layer already undone.
        assertEquals(
            "the crop does not ask for the smaller side of the cover: $crop",
            "min(iw,ih):min(iw,ih)",
            crop.substringAfter("crop=").replace("\\", ""),
        )
    }

    @Test
    fun `the tags the source adds about its own page are cleared`() {
        val options = DownloadOptions()

        val ppas = downloadArguments(audioPlan(options), options, createTempDirectory(), EngineAuthOptions(null))
            .filter { it.first == "--ppa" }
            .mapNotNull { it.second }

        val cleanup = ppas.first { it.startsWith("Metadata+ffmpeg_o:") }
        assertTrue(cleanup.contains("-metadata genre="))
        assertTrue(cleanup.contains("-metadata synopsis="))
        assertTrue(cleanup.contains("-metadata purl="))
        assertTrue(cleanup.contains("-metadata comment="))
    }

    @Test
    fun `the junk tags are kept when the setting is off`() {
        val options = DownloadOptions(cleanJunkTags = false)

        val ppas = downloadArguments(audioPlan(options), options, createTempDirectory(), EngineAuthOptions(null))
            .filter { it.first == "--ppa" }
            .mapNotNull { it.second }

        assertFalse(ppas.any { it.startsWith("Metadata") })
    }

    @Test
    fun `the album and the date the source provides are never cleared`() {
        val options = DownloadOptions()

        val cleared = downloadArguments(audioPlan(options), options, createTempDirectory(), EngineAuthOptions(null))
            .mapNotNull { it.second }
            .filter { it.contains("-metadata ") }

        // S11: a player groups by album and year, and the source already sends both.
        assertFalse(cleared.any { it.contains("album=") || it.contains("date=") })
    }

    @Test
    fun `the finished file keeps the source id as its name`() {
        val destination = createTempDirectory()

        val output = downloadArguments(audioPlan(DownloadOptions()), DownloadOptions(), destination, EngineAuthOptions(null))
            .first { it.first == "--output" }
            .second
            .orEmpty()

        assertTrue(output.startsWith(destination.absolutePath))
        assertTrue(output.endsWith("%(id)s.%(ext)s"))
    }

    @Test
    fun `the preview offers only the audio-only streams, best first`() {
        val streams = buildAudioStreams(
            listOf(
                RawFormat("137", videoCodec = "avc1.640028", audioCodec = "none", bitrateKbps = 4000),
                RawFormat("251", videoCodec = "none", audioCodec = "opus", bitrateKbps = 142),
                RawFormat("140", videoCodec = "none", audioCodec = "mp4a.40.2", bitrateKbps = 130),
                RawFormat("250", videoCodec = "none", audioCodec = "opus", bitrateKbps = 70),
                RawFormat("18", videoCodec = "avc1.42001E", audioCodec = "mp4a.40.2", bitrateKbps = 96),
            ),
        )

        assertEquals(listOf("251", "140", "250"), streams.map { it.formatId })
        assertEquals(listOf("opus", "aac", "opus"), streams.map { it.codec })
        assertEquals(listOf(142, 130, 70), streams.map { it.bitrateKbps })
    }

    @Test
    fun `the same codec at the same bitrate is one choice`() {
        val streams = buildAudioStreams(
            listOf(
                RawFormat("251", videoCodec = "none", audioCodec = "opus", bitrateKbps = 142),
                RawFormat("999", videoCodec = "none", audioCodec = "opus", bitrateKbps = 142),
            ),
        )

        assertEquals(1, streams.size)
    }

    @Test
    fun `a stream that declares no bitrate is not shown as zero`() {
        val streams = buildAudioStreams(
            listOf(RawFormat("251", videoCodec = "none", audioCodec = "opus", bitrateKbps = 0)),
        )

        assertNull(streams.single().bitrateKbps)
    }

    @Test
    fun `a source that reports no formats leaves no stream to pick`() {
        assertTrue(buildAudioStreams(null).isEmpty())
        assertTrue(buildResolvedSource(
            id = "abc",
            displayId = null,
            title = "Song",
            fullTitle = null,
            uploader = null,
            durationSeconds = 0,
            thumbnail = null,
            fallbackUrl = "https://example.com/watch",
        ).audioStreams.isEmpty())
    }

    @Test
    fun `the pinned stream reaches the format expression`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.OPUS, sourceStreamId = "251"))

        assertEquals("251/bestaudio[acodec^=opus]/bestaudio/best", plan.formatSelector)
    }

    @Test
    fun `a blank pinned stream falls back to the codec preference`() {
        val plan = audioPlan(DownloadOptions(format = AudioFormat.M4A, sourceStreamId = "  "))

        assertEquals("bestaudio[acodec^=mp4a]/bestaudio/best", plan.formatSelector)
    }

    private fun createTempDirectory(): File =
        File(System.getProperty("java.io.tmpdir"), "musiclea-engine-${System.nanoTime()}")
            .apply { mkdirs() }
}
