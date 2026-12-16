package com.musiclea.app.data.library

import com.musiclea.app.data.local.VideoEntity

/**
 * One video row exactly as MediaStore reports it, before normalization.
 */
data class VideoRow(
    val id: Long,
    val title: String?,
    val artist: String?,
    val durationMs: Long,
    val width: Int? = null,
    val height: Int? = null,
)

fun VideoRow.toVideoEntity(): VideoEntity = VideoEntity(
    id = id,
    title = title.cleanedMediaText() ?: UNKNOWN_TITLE,
    artist = artist.cleanedMediaText() ?: UNKNOWN_ARTIST,
    durationMs = durationMs.coerceAtLeast(0L),
    // MediaStore reports 0 when it does not know the size of the frame.
    width = width?.takeIf { it > 0 },
    height = height?.takeIf { it > 0 },
    uri = "content://media/external/video/media/$id",
)
