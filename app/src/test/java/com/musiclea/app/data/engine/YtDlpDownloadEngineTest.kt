package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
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

        val arguments = downloadArguments(audioPlan(DownloadOptions()), createTempDirectory(), jar)

        assertEquals("--cookies" to jar.absolutePath, arguments.first { it.first == "--cookies" })
    }

    @Test
    fun `a request without cookies stays anonymous`() {
        val arguments = downloadArguments(audioPlan(DownloadOptions()), createTempDirectory(), null)

        assertFalse(arguments.any { it.first == "--cookies" })
    }

    @Test
    fun `the preview reads the cookies too`() {
        val jar = File(System.getProperty("java.io.tmpdir"), "musiclea-jar-cookies.txt")

        val arguments = resolveArguments(jar)

        assertEquals("--cookies" to jar.absolutePath, arguments.first { it.first == "--cookies" })
    }

    @Test
    fun `the preview is anonymous without cookies`() {
        assertFalse(resolveArguments(null).any { it.first == "--cookies" })
    }

    @Test
    fun `the cover is cropped to a square when it is embedded`() {
        val arguments = downloadArguments(audioPlan(DownloadOptions()), createTempDirectory(), null)

        assertEquals(
            "ThumbnailsConvertor+ffmpeg_o:-vf crop=ih:ih",
            arguments.first { it.first == "--ppa" }.second,
        )
    }

    @Test
    fun `the finished file keeps the source id as its name`() {
        val destination = createTempDirectory()

        val output = downloadArguments(audioPlan(DownloadOptions()), destination, null)
            .first { it.first == "--output" }
            .second
            .orEmpty()

        assertTrue(output.startsWith(destination.absolutePath))
        assertTrue(output.endsWith("%(id)s.%(ext)s"))
    }

    private fun createTempDirectory(): File =
        File(System.getProperty("java.io.tmpdir"), "musiclea-engine-${System.nanoTime()}")
            .apply { mkdirs() }
}
