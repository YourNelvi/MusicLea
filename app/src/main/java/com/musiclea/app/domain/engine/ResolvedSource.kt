package com.musiclea.app.domain.engine

/**
 * What a URL points at, read without downloading the media.
 *
 * @property sourceId identifier the source gave for the media.
 * @property title display title.
 * @property artist uploader reported by the source, when it reports one.
 * @property durationMs length of the media, when known.
 * @property thumbnailUrl cover art of the media, when known.
 */
data class ResolvedSource(
    val sourceId: String,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
)
