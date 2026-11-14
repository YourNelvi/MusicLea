package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackEntity

/**
 * One audio row exactly as MediaStore reports it, before normalization.
 */
data class MediaRow(
    val id: Long,
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
)

private const val UNKNOWN_MARKER = "<unknown>"
private const val UNKNOWN_TITLE = "Unknown title"
private const val UNKNOWN_ARTIST = "Unknown artist"

fun MediaRow.toTrackEntity(): TrackEntity = TrackEntity(
    id = id,
    title = title.clean() ?: UNKNOWN_TITLE,
    artist = artist.clean() ?: UNKNOWN_ARTIST,
    album = album.clean(),
    durationMs = durationMs.coerceAtLeast(0L),
    uri = "content://media/external/audio/media/$id",
)

/**
 * MediaStore reports absent text as null, as a blank string, or as the literal `<unknown>`.
 * None of those are worth showing, so they collapse to null here.
 */
private fun String?.clean(): String? =
    this?.trim()?.takeUnless { it.isEmpty() || it == UNKNOWN_MARKER }
