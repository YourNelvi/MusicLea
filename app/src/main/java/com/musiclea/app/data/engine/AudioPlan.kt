package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions

/**
 * What the engine has to be asked for to produce the requested file.
 *
 * @property formatSelector the yt-dlp format expression, with a fallback so a source that lacks
 *   the preference still produces a file.
 * @property container the audio container the file is delivered in. It is never null: the
 *   selector's fallback is `best`, which on some sources is a muxed video, so every format runs
 *   the extractor instead of trusting whatever the source streams.
 * @property containerQuality the bitrate the audio is encoded at when the source audio cannot be
 *   copied into the container; ignored when it can.
 * @property embedsCoverArt whether the delivered container can hold the artwork as an attached
 *   picture, so the collection shows one instead of a blank square.
 */
internal data class AudioPlan(
    val formatSelector: String,
    val container: String,
    val containerQuality: String,
    val embedsCoverArt: Boolean,
)

/**
 * Chooses the request for a format and a quality.
 *
 * M4A and Opus exist in the sources themselves, so the file is usually copied into its container
 * rather than re-encoded: the extractor remuxes when the codec already matches. MP3 and FLAC do
 * not exist in the sources, so they are produced by converting the source audio, and a converted
 * file can never hold more than the original did.
 *
 * Every one of those containers can carry the artwork: the Python runtime ships mutagen, which
 * writes the Ogg Opus picture tag, so no format loses the cover while another keeps it.
 */
internal fun audioPlan(options: DownloadOptions): AudioPlan =
    when (options.format) {
        AudioFormat.OPUS -> AudioPlan(
            formatSelector = nativeSelector(codec = "opus", ceilingKbps = ceilingOf(options.quality)),
            container = "opus",
            containerQuality = lossyQuality(options.quality),
            embedsCoverArt = true,
        )

        AudioFormat.M4A -> AudioPlan(
            formatSelector = nativeSelector(codec = "mp4a", ceilingKbps = ceilingOf(options.quality)),
            container = "m4a",
            containerQuality = lossyQuality(options.quality),
            embedsCoverArt = true,
        )

        AudioFormat.MP3 -> AudioPlan(
            formatSelector = ANY_AUDIO,
            container = "mp3",
            containerQuality = lossyQuality(options.quality),
            embedsCoverArt = true,
        )

        AudioFormat.FLAC -> AudioPlan(
            formatSelector = ANY_AUDIO,
            // Lossless has no bitrate to ask for: the quality choice does not apply.
            container = "flac",
            containerQuality = "0",
            embedsCoverArt = true,
        )
    }

/** A preference for one codec that still yields a file when the source does not offer it. */
private fun nativeSelector(codec: String, ceilingKbps: Int?): String {
    val preferred = when (ceilingKbps) {
        null -> "bestaudio[acodec^=$codec]"
        else -> "bestaudio[acodec^=$codec][abr<=$ceilingKbps]"
    }
    return "$preferred/$ANY_AUDIO"
}

private fun ceilingOf(quality: AudioQuality): Int? = when (quality) {
    AudioQuality.BEST -> null
    AudioQuality.HIGH -> 160
    AudioQuality.MEDIUM -> 96
}

private fun lossyQuality(quality: AudioQuality): String = when (quality) {
    // yt-dlp reads 0 as "the best the encoder can do".
    AudioQuality.BEST -> "0"
    AudioQuality.HIGH -> "160K"
    AudioQuality.MEDIUM -> "96K"
}

private const val ANY_AUDIO = "bestaudio/best"
