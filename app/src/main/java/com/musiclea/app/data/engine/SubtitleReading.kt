package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.SubtitleTrack

/**
 * Reads the subtitle languages a source offers for a video.
 *
 * The wrapper's info mapper carries no subtitle accessor, so the listing is asked for as text:
 * `--list-subs` makes the engine print one table per kind of caption and leaves the media alone.
 * The table columns are padded to the widest cell, so the header line gives the offsets the rows
 * are read with, and a punctuation-heavy language name still arrives whole.
 */
internal fun listSubtitlesArguments(auth: EngineAuthOptions): List<Pair<String, String?>> = buildList {
    addAll(commonArguments(auth))
    add("--list-subs" to null)
}

/**
 * Turns the printed subtitle tables into the tracks the app offers.
 *
 * The engine lists automatic captions before the manual subtitles and prints an explanatory line
 * instead of a table when one kind is missing. When a language has both kinds, the manual track
 * wins because the engine prefers it when asked for that language.
 */
internal fun buildSubtitleTracks(output: String): List<SubtitleTrack> {
    val listed = mutableListOf<SubtitleTrack>()
    var automatic = false
    var columns: SubtitleColumns? = null

    output.lineSequence().forEach { raw ->
        val line = raw.stripAnsi().trimEnd()
        if (line.isBlank()) {
            columns = null
            return@forEach
        }
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith(AVAILABLE_PREFIX) -> {
                automatic = trimmed.contains(AUTOMATIC_MARKER, ignoreCase = true)
                columns = null
            }

            trimmed.startsWith(LANGUAGE_HEADER) -> {
                columns = subtitleColumns(trimmed)
            }

            else -> {
                val current = columns ?: return@forEach
                val language = current.language(line)
                if (!isLanguageCode(language)) return@forEach
                listed += SubtitleTrack(
                    language = language,
                    name = current.name(line),
                    formats = current.formats(line),
                    automatic = automatic,
                )
            }
        }
    }

    return listed.sortedBy { it.automatic }.distinctBy { it.language }
}

/** Where each column of one subtitle table starts on its lines. */
private data class SubtitleColumns(
    val languageStart: Int,
    val nameStart: Int?,
    val formatsStart: Int,
) {
    fun language(line: String): String =
        slice(line, languageStart, nameStart ?: formatsStart)

    fun name(line: String): String? =
        nameStart
            ?.let { start -> slice(line, start, formatsStart) }
            ?.takeIf { it.isNotEmpty() }

    fun formats(line: String): List<String> =
        slice(line, formatsStart, line.length)
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun slice(line: String, start: Int, end: Int): String {
        if (start >= line.length) return ""
        val stop = end.coerceAtMost(line.length)
        if (stop <= start) return ""
        return line.substring(start, stop).trim()
    }
}

/**
 * Reads the column offsets from the table header.
 *
 * The engine drops the name column when every row left it empty, so the header is the only place
 * that says whether the formats start right after the language or after a name too.
 */
private fun subtitleColumns(header: String): SubtitleColumns? {
    val language = header.indexOf("Language")
    val formats = header.indexOf("Formats")
    if (language < 0 || formats <= language) return null
    val name = header.indexOf("Name").takeIf { it in (language + 1) until formats }
    return SubtitleColumns(languageStart = language, nameStart = name, formatsStart = formats)
}

/** The shape of a language code the engine reports: no spaces and nothing sentence-like. */
private fun isLanguageCode(language: String): Boolean =
    language.isNotEmpty() &&
        language.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }

private fun String.stripAnsi(): String = replace(ANSI_ESCAPE, "")

private const val AVAILABLE_PREFIX = "[info] Available "
private const val AUTOMATIC_MARKER = "automatic captions"
private const val LANGUAGE_HEADER = "Language"
private val ANSI_ESCAPE = Regex("\u001B\\[[0-9;]*[A-Za-z]")
