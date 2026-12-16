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
    val albumId: Long? = null,
)

fun MediaRow.toTrackEntity(): TrackEntity = TrackEntity(
    id = id,
    title = title.cleanedMediaText() ?: UNKNOWN_TITLE,
    artist = artist.cleanedMediaText() ?: UNKNOWN_ARTIST,
    album = album.cleanedMediaText(),
    durationMs = durationMs.coerceAtLeast(0L),
    uri = "content://media/external/audio/media/$id",
    // MediaStore reports 0 when the device knows no album, and 0 addresses no picture.
    albumId = albumId?.takeIf { it > 0 },
)
