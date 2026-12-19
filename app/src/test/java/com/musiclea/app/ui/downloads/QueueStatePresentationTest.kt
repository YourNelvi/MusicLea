package com.musiclea.app.ui.downloads

import com.musiclea.app.data.download.FakeDownloadRepository
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins how the queue presents each state of section 5.
 *
 * Fraction and percentage belong to DOWNLOADING only; every state names itself; the active badge
 * counts the four active states and nothing else.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueStatePresentationTest {

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the fraction and the percentage are shown only while DOWNLOADING`() {
        DownloadState.entries.forEach { state ->
            val row = downloadRow(download(state = state), progress = 0.42f)
            if (state == DownloadState.DOWNLOADING) {
                assertEquals(0.42f, row.progress!!, 0.0001f)
                assertEquals(42, row.percent)
            } else {
                assertNull("$state must not show a fraction", row.progress)
                assertNull("$state must not show a percentage", row.percent)
            }
        }
    }

    @Test
    fun `every state names itself with the expected label and line`() {
        val expected = mapOf(
            DownloadState.QUEUED to ("Iniciando" to "En cola (esperando turno)"),
            DownloadState.INSPECTING to ("Leyendo" to "Leyendo enlace…"),
            DownloadState.DOWNLOADING to ("Descargando" to "Conectando y descargando…"),
            DownloadState.POST_PROCESSING to ("Finalizando" to "Procesando y guardando…"),
            DownloadState.FAILED to ("Error" to "La descarga falló"),
            DownloadState.CANCELED to ("Cancelado" to "Descarga cancelada"),
        )
        expected.forEach { (state, labels) ->
            val row = downloadRow(download(state = state, errorMessage = null))
            assertEquals(state.name, labels.first, row.label)
            assertEquals(state.name, labels.second, row.detail)
        }
        val blank = downloadRow(download(state = DownloadState.CANCELED, errorMessage = "   "))
        assertEquals("Descarga cancelada", blank.detail)
        val cancelled = downloadRow(download(state = DownloadState.CANCELED, errorMessage = "Cancelled"))
        assertEquals("Cancelled", cancelled.detail)
        val skipped = downloadRow(
            download(state = DownloadState.CANCELED, errorMessage = "That song is already in your collection"),
        )
        assertEquals("That song is already in your collection", skipped.detail)
        assertEquals("Guardado", downloadRow(download(state = DownloadState.COMPLETED)).label)
    }

    @Test
    fun `the active badge counts only the four active states`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val repository = FakeDownloadRepository()
        repository.publish(DownloadState.entries.map { state -> download(state = state, id = state.name) })
        val viewModel = AppViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.activeDownloads.collect {}
        }
        advanceUntilIdle()

        assertEquals(4, viewModel.activeDownloads.value)

        repository.publish(
            listOf(
                DownloadState.CANCELED,
                DownloadState.COMPLETED,
                DownloadState.FAILED,
            ).map { state -> download(state = state, id = state.name) },
        )
        advanceUntilIdle()
        assertEquals(0, viewModel.activeDownloads.value)

        repository.publish(
            listOf(
                DownloadState.INSPECTING,
                DownloadState.POST_PROCESSING,
            ).map { state -> download(state = state, id = state.name) },
        )
        advanceUntilIdle()
        assertEquals(2, viewModel.activeDownloads.value)
    }

    private fun download(
        state: DownloadState,
        id: String = "id",
        errorMessage: String? = null,
    ) = Download(
        id = id,
        sourceUrl = "https://example.com/song",
        sourceId = "source-1",
        title = "Song",
        artist = "Artist",
        durationMs = 60_000L,
        thumbnailUrl = null,
        state = state,
        bytesWritten = 1_000L,
        destinationUri = null,
        errorMessage = errorMessage,
        outputType = OutputType.AUDIO,
        createdAt = 0L,
    )
}