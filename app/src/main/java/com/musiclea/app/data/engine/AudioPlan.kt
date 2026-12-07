package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions

/**
 * What the engine has to be asked for to produce the requested file.
 *
 * @property formatSelector the yt-dlp format expression, with a fallback so a source that lacks
 *   the preference still produces a file.
 * @property container the container the audio is moved into after the download, or null to keep
 *   whatever the source used.
 * @property containerQuality the bitrate the audio is encoded at when the source audio cannot be
 *   copied into the container; ignored when it can.
 * @property embedsCoverArt whether the delivered container can hold the artwork as an attached
 *   picture, so the collection shows one instead of a blank square.
 */
internal data class AudioPlan(
    val formatSelector: String,
    val container: String?,
    val containerQuality: String?,
    val embedsCoverArt: Boolean,
) {
    /**
     * Whether the delivered file has to be rebuilt from the downloaded one.
     *
     * A rebuilt file is not necessarily a poorer one: moving Opus into an Ogg container copies
     * every bit and only drops the wrapper the source used.
     */
    val rebuilds: Boolean get() = container != null
}

/**
 * Chooses the request for a format and a quality.
 *
 * M4A exists in the sources themselves, so asking for it costs nothing: the file arrives exactly
 * as the source encoded it. Opus arrives in a WebM wrapper the system does not index as audio, so
 * it is moved into an Ogg container, which is a copy. MP3 and FLAC do not exist in the sources, so
 * they are produced by converting the source audio, and a converted file can never hold more than
 * the original did.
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
            container = null,
            containerQuality = null,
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
