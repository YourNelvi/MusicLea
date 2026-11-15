package com.musiclea.app.domain.engine

/**
 * The container the finished file is delivered in.
 *
 * Three of them come straight from the source and cost nothing; the other two are produced by
 * transcoding, which cannot recover anything the source did not send.
 */
enum class AudioFormat {
    /** Native to the sources that stream it. No conversion, no re-encoding. */
    OPUS,

    /** Native to the sources that stream it. No conversion, no re-encoding. */
    M4A,

    /** Produced by transcoding the source audio. Loses whatever the encoder discards. */
    MP3,

    /** Produced by transcoding the source audio. Lossless from here on, and large. */
    FLAC,
}

/** How much of the source audio the file keeps. */
enum class AudioQuality {
    /** Whatever the source has, up to its own maximum. */
    BEST,

    /** A ceiling of about 160 kbps. */
    HIGH,

    /** A ceiling of about 96 kbps. */
    MEDIUM,
}

/** What the user asked a download to produce. */
data class DownloadOptions(
    val format: AudioFormat = AudioFormat.OPUS,
    val quality: AudioQuality = AudioQuality.BEST,
)

/**
 * Whether the quality choice changes anything for this format.
 *
 * Lossless keeps every sample the source sent, so there is no ceiling left to choose. The
 * interface asks for a format first and a quality second, and this decides whether the second
 * question applies.
 */
val AudioFormat.acceptsQuality: Boolean
    get() = this != AudioFormat.FLAC
