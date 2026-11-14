package com.musiclea.app.domain.model

/**
 * A playable track, independent of where it came from.
 *
 * @property id stable identifier, unique across the library.
 * @property uri location the player resolves: a content:// or file:// URI.
 */
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val uri: String,
)
