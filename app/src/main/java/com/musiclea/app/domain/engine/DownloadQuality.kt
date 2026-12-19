package com.musiclea.app.domain.engine

/**
 * How a download names the quality it was produced with.
 *
 * The label is stored with the attempt, because the settings may change once the file is saved:
 * a finished download has to keep saying how it was made. Sound names its container and the
 * ceiling of its bitrate; a picture names the resolution and the container that were pinned, or
 * the ceiling the engine chose under when the user pinned nothing.
 */
fun downloadQualityLabel(options: DownloadOptions): String = when (options.outputType) {
    OutputType.AUDIO -> "${options.format.containerLabel()} · ${options.quality.ceilingLabel()}"
    OutputType.VIDEO -> options.videoQuality?.qualityLabel()
        ?: "Mejor hasta ${options.resolutionCap.maxHeight}p"
}

/** Formats the actual resolution and container detected on a finished video file. */
fun detectedVideoQualityLabel(height: Int?, extension: String): String {
    val resolution = height?.takeIf { it > 0 }?.let { "${it}p" }
    val container = extension.trim().takeIf { it.isNotEmpty() }?.uppercase()
    return listOfNotNull(resolution, container).joinToString(" · ")
}

/** Formats the actual bitrate and container detected on a finished audio file. */
fun detectedAudioQualityLabel(bitrateKbps: Int?, extension: String): String {
    val normalized = extension.trim().lowercase()
    val container = when (normalized) {
        "opus", "ogg" -> "Opus"
        "m4a", "mp4" -> "M4A"
        "" -> null
        else -> normalized.uppercase()
    }
    val bitrate = bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" }
    return listOfNotNull(container, bitrate).joinToString(" · ")
}

/** The container as the file will be named, not as the enum spells it. */
private fun AudioFormat.containerLabel(): String = when (this) {
    AudioFormat.OPUS -> "Opus"
    AudioFormat.M4A -> "M4A"
}

/** The bitrate ceiling as a short label: a profile, not a promise of a bitrate. */
private fun AudioQuality.ceilingLabel(): String = when (this) {
    AudioQuality.AUTO -> "Auto"
    AudioQuality.Q96 -> "96 kbps"
    AudioQuality.Q128 -> "128 kbps"
    AudioQuality.Q160 -> "160 kbps"
    AudioQuality.Q192 -> "192 kbps"
}

/** The resolution and the container of a pinned quality, or the container alone. */
private fun VideoQuality.qualityLabel(): String {
    val resolution = height?.let { "${it}p" }
    val container = container?.uppercase()
    return listOfNotNull(resolution, container).joinToString(" · ").ifEmpty { formatId }
}
