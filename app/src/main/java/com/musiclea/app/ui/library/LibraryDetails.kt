package com.musiclea.app.ui.library

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * What the details dialog reads for one row of the library.
 *
 * Both collections share the dialog, so a song and a video are described by the same fields; the
 * resolution is the only one a song answers with "Not reported".
 */
internal data class LibraryDetails(
    val medium: LibraryMedium,
    val id: Long,
    val title: String,
    val subtitle: String,
    val durationMs: Long,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long,
    val dateAddedMs: Long,
    val uri: String,
) {
    fun length(): String = durationMs.asDuration()

    fun size(): String = formatBytes(sizeBytes)

    fun dateAdded(): String = formatDateAdded(dateAddedMs)

    fun resolution(): String = when {
        width != null && height != null -> "$width × $height"
        height != null -> "${height}p"
        else -> "Not reported"
    }
}

internal fun Track.toDetails(): LibraryDetails = LibraryDetails(
    medium = LibraryMedium.AUDIO,
    id = id,
    title = title,
    subtitle = listOfNotNull(artist, album).joinToString(separator = " · "),
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
    uri = uri,
)

internal fun Video.toDetails(): LibraryDetails = LibraryDetails(
    medium = LibraryMedium.VIDEO,
    id = id,
    title = title,
    subtitle = artist,
    durationMs = durationMs,
    width = width,
    height = height,
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
    uri = uri,
)

/**
 * Renders a byte count in the largest unit that fits, or says the device did not report one.
 *
 * Zero is what MediaStore returns when it does not know the size, so it reads as unknown instead
 * of claiming the file is empty.
 */
internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Not reported"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit == 0) "$bytes B" else "%.1f %s".format(Locale.US, value, units[unit])
}

/** Renders the day the device added the file, or says it did not report one. */
internal fun formatDateAdded(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (epochMs <= 0L) return "Not reported"
    return Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()
}

/** Length as minutes and seconds, the way every player writes it. */
internal fun Long.asDuration(): String {
    val totalSeconds = this / 1_000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
