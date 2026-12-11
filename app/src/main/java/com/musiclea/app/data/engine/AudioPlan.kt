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
 * Both formats exist in the sources themselves, so the file is usually copied into its container
 * rather than re-encoded: the extractor remuxes when the codec already matches.
 *
 * The source is the ceiling. The source never sends more than about 142 kbps of Opus or 130 kbps
 * of AAC, so the two highest profiles copy the stream instead of encoding up to a bitrate the
 * source cannot fill. Only 96 and 128 ask the encoder for less than the source usually has.
 */
internal fun audioPlan(options: DownloadOptions): AudioPlan =
    when (options.format) {
        AudioFormat.OPUS -> AudioPlan(
            formatSelector = selector(options, codec = "opus"),
            container = "opus",
            containerQuality = qualityFlag(options.quality),
            embedsCoverArt = options.embedCover,
        )

        AudioFormat.M4A -> AudioPlan(
            formatSelector = selector(options, codec = "mp4a"),
            container = "m4a",
            containerQuality = qualityFlag(options.quality),
            embedsCoverArt = options.embedCover,
        )
    }

/**
 * The stream the request asks for.
 *
 * A stream the user pinned wins, with the codec preference as its fallback: a format id can
 * disappear between the preview and the download, and a download that cannot use the pinned
 * stream should still produce the file instead of failing over a menu that changed.
 */
private fun selector(options: DownloadOptions, codec: String): String {
    val preferred = options.sourceStreamId?.takeIf { it.isNotBlank() } ?: return "bestaudio[acodec^=$codec]/$ANY_AUDIO"
    return "$preferred/bestaudio[acodec^=$codec]/$ANY_AUDIO"
}

/**
 * The value handed to `--audio-quality`.
 *
 * `0` means "copy whatever the source sent", which is the honest answer for every profile at or
 * above the source ceiling. A lower profile asks the encoder for a real, smaller bitrate.
 */
private fun qualityFlag(quality: AudioQuality): String = when (quality) {
    AudioQuality.AUTO, AudioQuality.Q160, AudioQuality.Q192 -> "0"
    AudioQuality.Q96 -> "96K"
    AudioQuality.Q128 -> "128K"
}

private const val ANY_AUDIO = "bestaudio/best"
