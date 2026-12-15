package com.musiclea.app.domain.engine

/**
 * One video quality the engine reported for a link.
 *
 * The height is the number the engine reported, not a label: the label is derived from it, and
 * a stream without a resolution still has to be offered instead of being hidden.
 *
 * @property formatId the identifier the engine uses to pick the stream again.
 * @property height the vertical resolution, when the engine reported one.
 * @property container the file extension the stream is stored in, when it is known.
 * @property hasVideo whether the stream carries an image.
 * @property hasAudio whether the stream carries sound.
 * @property sizeBytes the size the engine estimated, when it knows one.
 */
data class VideoQuality(
    val formatId: String,
    val height: Int?,
    val container: String?,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val sizeBytes: Long?,
) {
    /** What the screen shows: the resolution when there is one, the container otherwise. */
    val label: String
        get() = height?.let { "${it}p" } ?: container?.uppercase() ?: formatId

    /** Whether the stream carries both tracks, so it downloads as a single file. */
    val isCombined: Boolean
        get() = hasVideo && hasAudio
}

/**
 * The resolution ceiling the user set.
 *
 * The ceiling is a limit to save space, so it tops out at 1080p: the app offers the qualities
 * the engine reported up to this height and never a higher one.
 */
enum class ResolutionCap(val maxHeight: Int) {
    P480(480),
    P720(720),
    P1080(1080),
}

/**
 * The video qualities the user can choose between.
 *
 * Only what the engine reported for that link is offered, and never a resolution above the
 * ceiling the user set. When a link offers nothing under the ceiling, the lowest quality it
 * does offer is kept: a link the user cannot download at all is worse than one downloaded above
 * the cap they chose.
 */
fun selectVideoQualities(
    reported: List<VideoQuality>,
    cap: ResolutionCap,
): List<VideoQuality> {
    val videos = reported.filter { it.hasVideo }
    val underCap = videos.filter { it.height == null || it.height <= cap.maxHeight }
    if (underCap.isNotEmpty()) {
        return underCap.sortedByDescending { it.height ?: Int.MIN_VALUE }
    }
    val lowest = videos.minByOrNull { it.height ?: Int.MAX_VALUE } ?: return emptyList()
    return listOf(lowest)
}

/** The quality the screen preselects: the best one on offer. */
fun defaultVideoQuality(
    reported: List<VideoQuality>,
    cap: ResolutionCap,
): VideoQuality? = selectVideoQualities(reported, cap).firstOrNull()
