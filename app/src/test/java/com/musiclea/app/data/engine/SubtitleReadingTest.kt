package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SubtitleReadingTest {

    @Test
    fun `the manual subtitles come before the automatic captions of the same language`() {
        val output = listOf(
            "[info] Available automatic captions for vid123:",
            header(nameColumn = true),
            row("fr", "French", "vtt, srv1"),
            row("en", "English", "vtt, srv1, ttml"),
            "[info] Available subtitles for vid123:",
            header(nameColumn = true),
            row("en", "English", "vtt, ttml"),
            row("es", "Spanish", "vtt, ttml"),
            row("pt", "", "vtt"),
        ).joinToString("\n")

        val tracks = buildSubtitleTracks(output)

        assertEquals(listOf("en", "es", "pt", "fr"), tracks.map { it.language })
        assertEquals(
            SubtitleTrack("en", "English", listOf("vtt", "ttml"), automatic = false),
            tracks[0],
        )
        assertEquals(
            SubtitleTrack("es", "Spanish", listOf("vtt", "ttml"), automatic = false),
            tracks[1],
        )
        assertEquals(
            SubtitleTrack("pt", null, listOf("vtt"), automatic = false),
            tracks[2],
        )
        assertEquals(
            SubtitleTrack("fr", "French", listOf("vtt", "srv1"), automatic = true),
            tracks[3],
        )
    }

    @Test
    fun `a table without a name column is still read`() {
        val output = listOf(
            "[info] Available automatic captions for vid123:",
            header(nameColumn = false),
            rowWithoutName("en", "vtt, srv1"),
            "[info] Available subtitles for vid123:",
            header(nameColumn = false),
            rowWithoutName("es", "vtt"),
        ).joinToString("\n")

        val tracks = buildSubtitleTracks(output)

        assertEquals(listOf("es", "en"), tracks.map { it.language })
        assertEquals(SubtitleTrack("es", null, listOf("vtt"), automatic = false), tracks[0])
        assertEquals(SubtitleTrack("en", null, listOf("vtt", "srv1"), automatic = true), tracks[1])
    }

    @Test
    fun `a video without subtitles reports none`() {
        val output = listOf(
            "vid123 has no automatic captions",
            "vid123 has no subtitles",
        ).joinToString("\n")

        assertTrue(buildSubtitleTracks(output).isEmpty())
    }

    @Test
    fun `automatic captions alone are listed when there are no manual ones`() {
        val output = listOf(
            "[info] Available automatic captions for vid123:",
            header(nameColumn = true),
            row("es", "Spanish", "vtt, srv1"),
            "vid123 has no subtitles",
        ).joinToString("\n")

        val tracks = buildSubtitleTracks(output)

        assertEquals(
            listOf(SubtitleTrack("es", "Spanish", listOf("vtt", "srv1"), automatic = true)),
            tracks,
        )
    }

    @Test
    fun `the listing asks the engine for the subtitles of one video`() {
        val jar = File("cookies/youtube_music/cookies.txt")

        assertEquals(
            listOf(
                "--no-playlist" to null,
                "--js-runtime" to "quickjs",
                "--cookies" to jar.absolutePath,
                "--list-subs" to null,
            ),
            listSubtitlesArguments(EngineAuthOptions(jar)),
        )
        assertEquals(
            listOf(
                "--no-playlist" to null,
                "--js-runtime" to "quickjs",
                "--list-subs" to null,
            ),
            listSubtitlesArguments(EngineAuthOptions(null)),
        )
    }

    @Test
    fun `an error line leaves no track behind`() {
        val output = listOf(
            "ERROR: Sign in to confirm you are not a bot",
            "[info] Available subtitles for vid123:",
        ).joinToString("\n")

        assertTrue(buildSubtitleTracks(output).isEmpty())
        assertNull(buildSubtitleTracks(output).firstOrNull())
    }

    private fun header(nameColumn: Boolean): String =
        if (nameColumn) {
            "Language".padEnd(LANGUAGE_WIDTH) + "Name".padEnd(NAME_WIDTH) + "Formats"
        } else {
            "Language".padEnd(LANGUAGE_ONLY_WIDTH) + "Formats"
        }

    private fun row(language: String, name: String, formats: String): String =
        language.padEnd(LANGUAGE_WIDTH) + name.padEnd(NAME_WIDTH) + formats

    private fun rowWithoutName(language: String, formats: String): String =
        language.padEnd(LANGUAGE_ONLY_WIDTH) + formats

    private companion object {
        const val LANGUAGE_WIDTH = 18
        const val NAME_WIDTH = 19
        const val LANGUAGE_ONLY_WIDTH = 9
    }
}
