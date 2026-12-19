package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.EngineAuthOptions
import java.io.File

/**
 * What the engine has to be asked for to produce the requested video.
 *
 * @property formatSelector the yt-dlp format expression. A stream that already carries both
 *   tracks is asked for as it is; a stream with only an image is merged with the best audio.
 * @property mergesTracks whether the engine has to combine two tracks into one file.
 * @property container the container the merged file is delivered in, or null when nothing is
 *   merged and the source's own container is kept.
 */
internal data class VideoPlan(
    val formatSelector: String,
    val mergesTracks: Boolean,
    val container: String?,
)

/**
 * Chooses the video the download asks for.
 *
 * The quality the user pinned in the preview wins, and the engine is told what that stream is:
 * a stream that already carries the sound is downloaded whole, and a stream with only an image
 * is merged with the best audio the source sends. Without a pinned quality the ceiling decides,
 * and the ceiling is never crossed: the expression stops at the height the user set.
 *
 * The ceiling has a second choice behind it. A source that only sends one file with the picture
 * and the sound together (a Pinterest video pin, for one) has no video-only stream to pick, and
 * asking for one alone fails with "Requested format is not available". The whole file under the
 * same ceiling is asked for then, so the download happens instead of the error.
 */
internal fun videoPlan(options: DownloadOptions): VideoPlan {
    val chosen = options.videoQuality
    val ceiling = options.resolutionCap.maxHeight
    return when {
        chosen == null -> VideoPlan(
            formatSelector = "bestvideo[height<=$ceiling]+bestaudio/best[height<=$ceiling]",
            mergesTracks = true,
            container = DEFAULT_MERGE_CONTAINER,
        )

        chosen.isCombined -> VideoPlan(
            formatSelector = chosen.formatId,
            mergesTracks = false,
            container = null,
        )

        else -> VideoPlan(
            formatSelector = "${chosen.formatId}+bestaudio",
            mergesTracks = true,
            container = chosen.container ?: DEFAULT_MERGE_CONTAINER,
        )
    }
}

/**
 * The request that produces the video file.
 *
 * The audio request extracts the sound out of the file; the video request does the opposite and
 * keeps the image, so it never asks for the audio extractor. The cover is not cropped to a square
 * here: a video cover is a frame, not the artwork of a record.
 */
internal fun videoDownloadArguments(
    plan: VideoPlan,
    options: DownloadOptions,
    destination: File,
    auth: EngineAuthOptions,
): List<Pair<String, String?>> = buildList {
    addAll(commonArguments(auth))
    add("--format" to plan.formatSelector)
    if (plan.mergesTracks) {
        add("--merge-output-format" to plan.container)
    }
    add("--embed-metadata" to null)
    if (options.embedCover) {
        add("--embed-thumbnail" to null)
    }
    metadataArguments(options)?.let { add("--ppa" to it) }
    // Subtitles only travel when the user asked for one and the setting allows it. Both kinds of
    // caption are requested for the picked language because a source keeps them apart; the engine
    // prefers the manual track when both exist. The track is embedded in the video file instead
    // of becoming a second file the user has to carry next to it.
    val subtitleLanguage = options.subtitleLanguage
        ?.takeIf { it.isNotBlank() }
        ?.takeIf { options.downloadSubtitles }
    if (subtitleLanguage != null) {
        add("--write-subs" to null)
        add("--write-auto-subs" to null)
        add("--sub-langs" to subtitleLanguage)
        add("--embed-subs" to null)
    }
    options.bandwidthLimit.ytDlpRate?.let { add("--limit-rate" to it) }
    add("--output" to "${destination.absolutePath}/%(id)s.%(ext)s")
    add("--newline" to null)
}

/** The container a merged video is delivered in when the source did not say. */
private const val DEFAULT_MERGE_CONTAINER = "mp4"
