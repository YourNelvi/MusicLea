package com.musiclea.app.ui.downloads

import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class DownloadPresentationTest {

    @Test
    fun `a waiting download says it is waiting`() {
        val row = downloadRow(download(state = DownloadState.QUEUED))

        assertEquals("En cola (esperando turno)", row.detail)
        assertNull(row.progress)
    }

    @Test
    fun `a running download says it is running and carries the fraction`() {
        val row = downloadRow(download(state = DownloadState.DOWNLOADING), progress = 0.42f)

        assertEquals("Descargando", row.detail)
        assertEquals(0.42f, row.progress!!, 0.001f)
        assertEquals(42, row.percent)
    }

    @Test
    fun `a running download without a report has no percentage and no bar`() {
        val row = downloadRow(download(state = DownloadState.DOWNLOADING), progress = null)

        assertEquals("Conectando y descargando…", row.detail)
        assertNull(row.progress)
        assertNull(row.percent)
    }

    @Test
    fun `a running download never reports more than all of it`() {
        assertEquals(1f, downloadRow(download(state = DownloadState.DOWNLOADING), progress = 1.4f).progress!!, 0.001f)
    }

    @Test
    fun `a download reading the link says so and carries no fraction`() {
        val row = downloadRow(download(state = DownloadState.INSPECTING), progress = 0.42f)

        assertEquals("Leyendo enlace…", row.detail)
        assertEquals("Leyendo", row.label)
        assertNull(row.progress)
    }

    @Test
    fun `a download being finished says so and carries no fraction`() {
        val row = downloadRow(download(state = DownloadState.POST_PROCESSING), progress = 0.42f)

        assertEquals("Procesando y guardando…", row.detail)
        assertEquals("Finalizando", row.label)
        assertNull(row.progress)
    }

    @Test
    fun `a canceled download says it was canceled and not that it failed`() {
        val row = downloadRow(
            download(state = DownloadState.CANCELED, errorMessage = "Cancelled"),
        )

        assertEquals("Cancelled", row.detail)
        assertEquals("Cancelado", row.label)
    }

    @Test
    fun `a finished download shows the artist, the length and the size`() {
        val row = downloadRow(
            download(
                state = DownloadState.COMPLETED,
                artist = "jawed",
                durationMs = 19_000,
                bytesWritten = 247_745,
            ),
        )

        assertEquals("jawed · 0:19 · 247.7 kB", row.detail)
    }

    @Test
    fun `a finished download without an artist still shows what is known`() {
        val row = downloadRow(
            download(
                state = DownloadState.COMPLETED,
                artist = null,
                durationMs = 180_000,
                bytesWritten = 1_689_503,
            ),
        )

        assertEquals("3:00 · 1.7 MB", row.detail)
    }

    @Test
    fun `a finished download that knows nothing but the file still says where it is`() {
        val row = downloadRow(
            download(state = DownloadState.COMPLETED, artist = null, durationMs = null, bytesWritten = 0),
        )

        assertEquals("En tu colección de música", row.detail)
    }

    @Test
    fun `a finished video says it is in the video collection`() {
        val row = downloadRow(
            download(
                state = DownloadState.COMPLETED,
                artist = null,
                durationMs = null,
                bytesWritten = 0,
                outputType = OutputType.VIDEO,
            ),
        )

        assertEquals("En tu colección de videos", row.detail)
    }

    @Test
    fun `a finished download missing its cover says so instead of hiding it`() {
        val row = downloadRow(
            download(state = DownloadState.COMPLETED, warning = "Saved without the cover art"),
        )

        assertEquals("jawed · 0:19 · 247.7 kB · Saved without the cover art", row.detail)
    }

    @Test
    fun `a failed download shows the reason the engine gave`() {
        val row = downloadRow(download(state = DownloadState.FAILED, errorMessage = "HTTP Error 403"))

        assertEquals("HTTP Error 403", row.detail)
    }

    @Test
    fun `a failed download without a reason still says it failed`() {
        val row = downloadRow(download(state = DownloadState.FAILED, errorMessage = null))

        assertEquals("La descarga falló", row.detail)
    }

    @Test
    fun `every state carries the word that names it`() {
        assertEquals("Iniciando", downloadRow(download(state = DownloadState.QUEUED)).label)
        assertEquals("Leyendo", downloadRow(download(state = DownloadState.INSPECTING)).label)
        assertEquals("Descargando", downloadRow(download(state = DownloadState.DOWNLOADING)).label)
        assertEquals("Finalizando", downloadRow(download(state = DownloadState.POST_PROCESSING)).label)
        assertEquals("Guardado", downloadRow(download(state = DownloadState.COMPLETED)).label)
        assertEquals("Error", downloadRow(download(state = DownloadState.FAILED)).label)
        assertEquals("Cancelado", downloadRow(download(state = DownloadState.CANCELED)).label)
    }

    @Test
    fun `the art comes from the thumbnail the source reported`() {
        val withArt = downloadRow(download(thumbnailUrl = "https://i.ytimg.com/vi/jNQXAC9IVRw/hq.jpg"))
        val withoutArt = downloadRow(download(thumbnailUrl = "   "))

        assertEquals("https://i.ytimg.com/vi/jNQXAC9IVRw/hq.jpg", withArt.thumbnailUrl)
        assertNull(withoutArt.thumbnailUrl)
    }

    @Test
    fun `the headline never repeats the link while the source is being resolved`() {
        assertEquals(
            "Leyendo el enlace",
            downloadRow(download(title = "", sourceUrl = "https://www.youtube.com/watch?v=jNQXAC9IVRw")).title,
        )
        assertEquals(
            "Leyendo el enlace",
            downloadRow(download(title = "https://www.youtube.com/watch?v=jNQXAC9IVRw")).title,
        )
        assertEquals("Me at the zoo", downloadRow(download(title = "Me at the zoo")).title)
    }

    @Test
    fun `a download carries the quality it was produced with`() {
        val row = downloadRow(download(qualityLabel = "M4A · 128 kbps"))

        assertEquals("M4A · 128 kbps", row.quality)
    }

    @Test
    fun `a download without a quality says nothing about one`() {
        assertNull(downloadRow(download(qualityLabel = null)).quality)
        assertNull(downloadRow(download(qualityLabel = "   ")).quality)
    }

    @Test
    fun `a download carries the date it was created`() {
        val row = downloadRow(download(createdAt = 1_767_225_600_000), zone = ZoneId.of("UTC"))

        assertEquals("2026-01-01", row.date)
    }

    @Test
    fun `a download without a date shows no date`() {
        assertNull(downloadRow(download(createdAt = 0L)).date)
    }

    @Test
    fun `lengths read as a clock`() {
        assertEquals("0:19", formatDuration(19_000))
        assertEquals("3:00", formatDuration(180_000))
        assertEquals("1:02:05", formatDuration(3_725_000))
    }

    @Test
    fun `sizes read in the unit that fits`() {
        assertEquals("900 B", formatBytes(900))
        assertEquals("247.7 kB", formatBytes(247_745))
        assertEquals("1.7 MB", formatBytes(1_689_503))
    }
}

private fun download(
    state: DownloadState = DownloadState.COMPLETED,
    title: String = "Me at the zoo",
    sourceUrl: String = "https://www.youtube.com/watch?v=jNQXAC9IVRw",
    artist: String? = "jawed",
    durationMs: Long? = 19_000,
    thumbnailUrl: String? = null,
    bytesWritten: Long = 247_745,
    errorMessage: String? = null,
    warning: String? = null,
    outputType: OutputType = OutputType.AUDIO,
    qualityLabel: String? = null,
    createdAt: Long = 0L,
): Download = Download(
    id = "id",
    sourceUrl = sourceUrl,
    sourceId = "jNQXAC9IVRw",
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    state = state,
    bytesWritten = bytesWritten,
    destinationUri = null,
    errorMessage = errorMessage,
    warning = warning,
    outputType = outputType,
    qualityLabel = qualityLabel,
    createdAt = createdAt,
)
