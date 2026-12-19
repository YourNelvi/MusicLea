package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedPlaylist
import java.net.URI

/**
 * Reads the entries of a playlist without downloading them.
 *
 * The wrapper's info mapper only knows how to describe one video, so the playlist is asked for
 * line by line: `--flat-playlist` keeps the listing cheap, and `--print` asks for exactly the
 * fields an entry needs. The fields are separated by a character a title cannot hold, so a title
 * with any punctuation still arrives whole.
 */
internal fun playlistArguments(
    auth: EngineAuthOptions,
    maxEntries: Int? = null,
): List<Pair<String, String?>> = buildList {
    add("--flat-playlist" to null)
    maxEntries?.let { add("--playlist-end" to it.toString()) }
    add(JS_RUNTIME_OPTION to JS_RUNTIME_VALUE)
    add("--print" to PLAYLIST_ENTRY_TEMPLATE)
    auth.cookieFile?.let { add("--cookies" to it.absolutePath) }
}

internal val PLAYLIST_ENTRY_TEMPLATE: String = listOf(
    "%(playlist_index)s",
    "%(id)s",
    "%(title)s",
    "%(uploader)s",
    "%(duration)s",
    "%(playlist_title)s",
    "%(url)s",
).joinToString(FIELD_SEPARATOR.toString())

/**
 * Whether a link addresses a playlist page instead of one song.
 *
 * A watch link that carries a `list` parameter still points at one song: the parameter only says
 * which list it was found in, and downloading the whole list from a song link would surprise the
 * user. Only the playlist page itself is treated as a playlist.
 */
internal fun isPlaylistLink(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    val path = uri.path.orEmpty().trimEnd('/')
    if (host in YOUTUBE_HOSTS && path == PLAYLIST_PATH) return true
    return host == MUSIC_YOUTUBE_HOST && path.startsWith(MUSIC_BROWSE_PREFIX)
}

/**
 * Turns the printed lines into the playlist the app works with.
 *
 * A line that carries no identifier cannot be downloaded, so it is dropped instead of becoming a
 * row that would fail later. The playlist name is repeated on every line; the first one wins.
 */
internal fun buildResolvedPlaylist(output: String): ResolvedPlaylist {
    val rows = output.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull(::parseRow)
        .toList()
    return ResolvedPlaylist(
        title = rows.firstNotNullOfOrNull { it.playlistTitle },
        entries = rows.mapIndexedNotNull { position, row -> row.toEntry(position + 1) },
    )
}

private fun parseRow(line: String): PlaylistRow? {
    val fields = line.split(FIELD_SEPARATOR)
    if (fields.size < PLAYLIST_FIELDS) return null
    return PlaylistRow(
        index = fields[0].toIntOrNull(),
        id = fields[1].sourceValue(),
        title = fields[2].takeIf { it.isNotBlank() },
        uploader = fields[3].sourceValue(),
        durationSeconds = fields[4].sourceValue()?.toLongOrNull(),
        playlistTitle = fields[5].sourceValue(),
        url = fields[6].sourceValue(),
    )
}

/** What one printed line reported, before it is turned into an entry. */
private data class PlaylistRow(
    val index: Int?,
    val id: String?,
    val title: String?,
    val uploader: String?,
    val durationSeconds: Long?,
    val playlistTitle: String?,
    val url: String?,
)

/**
 * The entry this row describes, or null when it cannot be downloaded.
 *
 * A missing title falls back to the identifier, because a row with a blank name is unreadable; a
 * missing link is rebuilt from the identifier, which is all an entry needs to be downloaded.
 */
private fun PlaylistRow.toEntry(position: Int): PlaylistEntry? {
    val sourceId = id ?: return null
    return PlaylistEntry(
        index = index?.takeIf { it > 0 } ?: position,
        sourceId = sourceId,
        url = url ?: "$WATCH_URL$sourceId",
        title = title ?: sourceId,
        artist = uploader,
        durationMs = durationSeconds?.takeIf { it > 0 }?.times(MILLIS_PER_SECOND),
    )
}

/** The value the source prints when it has nothing to report for a field. */
private fun String.sourceValue(): String? =
    takeIf { it.isNotBlank() && !it.equals(MISSING_VALUE, ignoreCase = true) }

private const val FIELD_SEPARATOR = '\u001F'
private const val PLAYLIST_FIELDS = 7
private const val PLAYLIST_PATH = "/playlist"
private const val MUSIC_BROWSE_PREFIX = "/browse/"
private const val MUSIC_YOUTUBE_HOST = "music.youtube.com"
private const val WATCH_URL = "https://www.youtube.com/watch?v="
private const val MISSING_VALUE = "NA"
private const val MILLIS_PER_SECOND = 1_000L
private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")
