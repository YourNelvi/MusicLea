package com.musiclea.app.ui.downloads

import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * What one download row says, worked out away from the screen so it can be tested without drawing.
 *
 * @property title the headline: the track's name, or a placeholder while the source is resolved.
 * @property detail the line under it, which changes with the state.
 * @property label the word that names the state, for readers that cannot see the mark.
 * @property state where the attempt stands, which the row draws as its own mark.
 * @property progress how much is done, between 0 and 1, only while the download runs.
 * @property percent the same amount as a whole percentage, only while the download runs.
 * @property quality how the file was produced (`M4A · 128 kbps`, `720p · MP4`), when it is known.
 * @property date the day the attempt was created, when it carries one.
 * @property thumbnailUrl cover art reported by the source, when it reported one.
 */
data class DownloadRow(
    val title: String,
    val detail: String,
    val label: String,
    val state: DownloadState,
    val progress: Float?,
    val percent: Int?,
    val quality: String?,
    val date: String?,
    val thumbnailUrl: String?,
)

fun downloadRow(
    download: Download,
    progress: Float? = null,
    zone: ZoneId = ZoneId.systemDefault(),
    transferStats: String? = null,
): DownloadRow {
    val state = download.state
    val fraction = progress
        ?.takeIf { state == DownloadState.DOWNLOADING }
        ?.coerceIn(0f, 1f)
    val percent = fraction?.let { (it * 100).roundToInt() }

    return DownloadRow(
        // Before the source is resolved the stored title is still the link the user pasted, and a
        // link is not a name.
        title = download.title
            .takeIf { it.isNotBlank() && it != download.sourceUrl }
            ?: "Leyendo el enlace",
        detail = when (state) {
            DownloadState.QUEUED -> "En cola (esperando turno)"
            DownloadState.INSPECTING -> "Leyendo enlace…"
            DownloadState.DOWNLOADING -> when {
                !transferStats.isNullOrBlank() -> "Descargando · $transferStats"
                fraction == null || fraction <= 0f -> "Conectando y descargando…"
                else -> "Descargando"
            }
            DownloadState.POST_PROCESSING -> "Procesando y guardando…"
            DownloadState.COMPLETED -> download.finishedDetail()
            DownloadState.FAILED -> download.errorMessage
                ?.takeIf { it.isNotBlank() }
                ?: "La descarga falló"
            DownloadState.CANCELED -> download.errorMessage
                ?.takeIf { it.isNotBlank() }
                ?: "Descarga cancelada"
        },
        label = when (state) {
            DownloadState.QUEUED -> "Iniciando"
            DownloadState.INSPECTING -> "Leyendo"
            DownloadState.DOWNLOADING -> "Descargando"
            DownloadState.POST_PROCESSING -> "Finalizando"
            DownloadState.COMPLETED -> "Guardado"
            DownloadState.FAILED -> "Error"
            DownloadState.CANCELED -> "Cancelado"
        },
        state = state,
        progress = fraction,
        percent = percent,
        quality = download.qualityLabel?.takeIf { it.isNotBlank() },
        date = formatDownloadDate(download.createdAt, zone),
        thumbnailUrl = download.thumbnailUrl?.takeIf { it.isNotBlank() },
    )
}

/**
 * The day the attempt was created, or nothing when the row carries no date.
 *
 * The date is part of the attempt, so a download that was made weeks ago still says when it
 * happened; a row without a date says nothing instead of showing a day in 1970.
 */
fun formatDownloadDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
    if (epochMs <= 0L) return null
    return Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()
}

/**
 * Everything a finished download can tell: who made it, how long it is and how much it weighs,
 * plus anything the app could not verify about the file.
 *
 * Any part the source did not report is left out instead of shown as a hole. The collection the
 * file rests in is named by the medium: a video is not in the music collection.
 */
private fun Download.finishedDetail(): String {
    val parts = listOfNotNull(
        artist?.takeIf { it.isNotBlank() },
        durationMs?.takeIf { it > 0 }?.let(::formatDuration),
        bytesWritten.takeIf { it > 0 }?.let(::formatBytes),
        warning?.takeIf { it.isNotBlank() },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: when (outputType) {
        OutputType.AUDIO -> "En tu colección de música"
        OutputType.VIDEO -> "En tu colección de videos"
    }
}

/** A length as a clock reads it: `0:19`, `3:00`, `1:02:05`. */
fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

/** A file size in the unit that fits it: `900 B`, `247.7 kB`, `1.7 MB`. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1_000) return "$bytes B"
    var value = bytes / 1_000.0
    var unit = 0
    while (value >= 1_000 && unit < SIZE_UNITS.lastIndex) {
        value /= 1_000
        unit++
    }
    return String.format(Locale.ROOT, "%.1f %s", value, SIZE_UNITS[unit])
}

private val SIZE_UNITS = listOf("kB", "MB", "GB", "TB")
