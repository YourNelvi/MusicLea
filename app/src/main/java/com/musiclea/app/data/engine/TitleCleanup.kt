package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.OutputType

/**
 * Removes the decoration YouTube wraps a song in.
 *
 * The list comes from the script the user already ran over their own collection, so the same
 * titles keep the same readable name here. It is regex, not a catalog: no network call, no guess
 * about what the song is, and nothing disappears that the source did not literally write.
 */
internal fun cleanTitle(title: String): String = settle(title) { value ->
    var cleaned = value
    NOISE.forEach { pattern -> cleaned = pattern.replace(cleaned, " ") }
    cleaned
}

/** Removes the channel decoration (`- Topic`, `VEVO`, `Official`) from the artist. */
internal fun cleanArtist(artist: String): String {
    var cleaned = artist
    ARTIST_NOISE.forEach { pattern -> cleaned = pattern.replace(cleaned, "") }
    return tidy(cleaned)
}

/**
 * Applies the noise removal until it stops changing the value.
 *
 * One pass can uncover a fragment the outer decoration was hiding — a remaster note inside a
 * bracket, for instance — which is why the desktop script looped as well.
 */
private fun settle(title: String, clean: (String) -> String): String {
    var current = tidy(clean(title))
    while (true) {
        val next = tidy(clean(current))
        if (next == current) return current
        current = next
    }
}

/** Collapses the gaps the removed fragments leave and trims the separators they expose. */
private fun tidy(text: String): String =
    text.replace(WHITESPACE, " ").trim(*EDGE_MARKS)

/**
 * Ensures the embedded `artist` tag carries the performing/main artist instead of yt-dlp's
 * description-parsed artist list (which on YouTube Music auto-generated tracks often includes
 * songwriters' legal names from the "Provided to YouTube" credits).
 *
 * Runs before [titleCleanupCommands] so any `- Topic`, `VEVO`, or `Official` decoration on
 * `meta_artist` is still stripped.
 */
internal fun artistMetadataCommands(options: DownloadOptions): List<String> {
    if (options.outputType != OutputType.AUDIO) return emptyList()
    val override = options.artistOverride?.trim()?.takeIf { it.isNotEmpty() }
    return if (override != null) {
        val escaped = override.replace("\\", "\\\\")
        listOf(
            "--parse-metadata",
            "id:%(meta_artist)s",
            "--replace-in-metadata",
            "meta_artist",
            "^.*$",
            escaped,
        )
    } else {
        listOf("--parse-metadata", "uploader:%(meta_artist)s")
    }
}

/**
 * The tokens that make the engine write the cleaned tags.
 *
 * The engine takes three values for `--replace-in-metadata`, which its request builder cannot
 * express as a single option, so these travel as raw command tokens. The tags are cleaned after
 * the source metadata is read and before it is written, so the file carries the readable name
 * while the output template still uses the source id.
 */
internal fun titleCleanupCommands(options: DownloadOptions): List<String> {
    if (!options.cleansTags) return emptyList()
    return buildList {
        // A second pass, mirroring the loop the desktop script used.
        repeat(NOISE_PASSES) {
            NOISE_PATTERNS.forEach { pattern ->
                addAll(
                    listOf(
                        "--replace-in-metadata",
                        TITLE_FIELD,
                        caseInsensitive(pattern),
                        "",
                    ),
                )
            }
        }
        addAll(listOf("--replace-in-metadata", TITLE_FIELD, COLLAPSE_PATTERN, " "))
        addAll(listOf("--replace-in-metadata", TITLE_FIELD, EDGES_PATTERN, ""))
        ARTIST_FIELDS.forEach { field ->
            ARTIST_NOISE_PATTERNS.forEach { pattern ->
                addAll(listOf("--replace-in-metadata", field, caseInsensitive(pattern), ""))
            }
            addAll(listOf("--replace-in-metadata", field, COLLAPSE_PATTERN, " "))
            addAll(listOf("--replace-in-metadata", field, EDGES_PATTERN, ""))
        }
    }
}

/**
 * Whether the tags are cleaned.
 *
 * Asking for a cleaned file name implies the tag: a file whose visible name lost the decoration
 * but whose title tag kept it would describe the same song two different ways.
 */
internal val DownloadOptions.cleansTags: Boolean
    get() = cleanTitle || cleanFileName

private fun caseInsensitive(pattern: String): String = "(?i)$pattern"

private val NOISE_PATTERNS = listOf(
    """\(\s*official\s*(music\s*)?video\s*\)""",
    """\[\s*official\s*(music\s*)?video\s*\]""",
    """\(\s*official\s*audio\s*\)""",
    """\[\s*official\s*audio\s*\]""",
    """\(\s*lyric\s*video\s*\)""",
    """\(\s*lyrics?\s*\)""",
    """\[\s*lyrics?\s*\]""",
    """\(\s*letra\s*\)""",
    """\[\s*letra\s*\]""",
    """\(\s*video\s*oficial\s*\)""",
    """\(\s*audio\s*(oficial)?\s*\)""",
    """\(\s*hd\s*\)""",
    """\[\s*hd\s*\]""",
    """\(\s*4k\s*(remaster)?\s*\)""",
    """\[\s*4k\s*(remaster)?\s*\]""",
    """\(\s*visualizer\s*\)""",
    """\(\s*(performance|dance|piano)\s*video\s*\)""",
    """\(\s*(en\s*vivo|live)[^)]*\)""",
    """\[\s*(official|remaster(ed)?|audio)[^\]]*\]""",
    """\(\s*(official|remaster(ed)?)[^)]*\)""",
    """\(\s*prod\.?[^)]*\)""",
    """\(\s*color\s*coded\s*\)""",
    """\(\s*m\s*/\s*v\s*\)""",
    """\(\s*mv\s*\)""",
    """\s+m\s*/\s*v\s*$""",
    """\s+mv\s*$""",
)

private val NOISE = NOISE_PATTERNS.map { Regex(it, RegexOption.IGNORE_CASE) }

private val ARTIST_NOISE_PATTERNS = listOf(
    """\s*-\s*topic$""",
    """\s*vevo$""",
    """\s*official$""",
)

private val ARTIST_NOISE = ARTIST_NOISE_PATTERNS.map { Regex(it, RegexOption.IGNORE_CASE) }

private val WHITESPACE = Regex("""\s+""")

private val EDGE_MARKS = charArrayOf(' ', '-', '\u2013', '\u2014')

private const val NOISE_PASSES = 2
private const val TITLE_FIELD = "title"

/**
 * The fields the channel decoration can sit in.
 *
 * Which one reaches the artist tag depends on what the source publishes, so all of them lose the
 * decoration instead of guessing which field the metadata postprocessor will read.
 */
private val ARTIST_FIELDS = listOf("meta_artist", "artist", "creator", "uploader")
private const val COLLAPSE_PATTERN = """\s+"""
private const val EDGES_PATTERN = """^[\s\-–—]+|[\s\-–—]+$"""
