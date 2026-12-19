package com.musiclea.app.domain.engine

/**
 * What a URL points at, read without downloading the media.
 *
 * @property sourceId identifier the source gave for the media.
 * @property title display title.
 * @property artist uploader reported by the source, when it reports one.
 * @property durationMs length of the media, when known.
 * @property thumbnailUrl cover art of the media, when known.
 * @property audioStreams the audio streams the source offers, best first. Empty when the source
 *   reports none, which is the case for the sources that hide their format list.
 * @property videoQualities the video qualities the source offers, best first. Empty when the
 *   source reports no image track.
 * @property album album name reported by the source, when known.
 * @property trackNumber track number reported by the source, when known.
 */
data class ResolvedSource(
    val sourceId: String,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
    val audioStreams: List<AudioStream> = emptyList(),
    val videoQualities: List<VideoQuality> = emptyList(),
    val album: String? = null,
    val trackNumber: Int? = null,
)
