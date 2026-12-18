package com.musiclea.app.domain.engine

/**
 * What a link points at: one song, or a list of them.
 *
 * The engine decides which one it is, because only the source knows how a playlist link works.
 * Everything above this port treats the two the same way until the files are downloaded.
 */
sealed interface ResolvedLink {

    /** The name a screen shows for the link, before its card is chosen. */
    val title: String?

    /** A single song. */
    data class Track(val source: ResolvedSource) : ResolvedLink {
        override val title: String get() = source.title
    }

    /** A playlist, with its entries in the order it plays them. */
    data class Playlist(val playlist: ResolvedPlaylist) : ResolvedLink {
        override val title: String? get() = playlist.title
    }
}

/**
 * One entry of a playlist, as the source lists it before anything is downloaded.
 *
 * @property index position in the playlist, from 1, as the source numbers it.
 * @property sourceId identifier the source gave for this entry.
 * @property url the link to download this entry on its own.
 * @property title display title.
 * @property artist uploader, when the source lists one.
 * @property durationMs length of the entry, when the listing reports it.
 */
data class PlaylistEntry(
    val index: Int,
    val sourceId: String,
    val url: String,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
)

/**
 * A playlist the engine listed, without downloading anything.
 *
 * @property title name of the playlist, when the source reports one.
 * @property entries the songs it holds, in play order.
 */
data class ResolvedPlaylist(
    val title: String?,
    val entries: List<PlaylistEntry>,
)
