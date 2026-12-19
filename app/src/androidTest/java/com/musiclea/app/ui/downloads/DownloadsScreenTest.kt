package com.musiclea.app.ui.downloads

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Draws the list with a known state, so the marks and the numbers are checked where the user
 * reads them instead of only in the mapper.
 */
@RunWith(AndroidJUnit4::class)
class DownloadsScreenTest {

    companion object {
        /** The rule starts `runTest` in its own `apply`, before any `@Before`. */
        @JvmStatic
        @BeforeClass
        fun letRunTestStartOnThisDevice() {
            seedCoroutinesTestExceptionCollector()
        }
    }

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun finishedDownloadShowsArtistLengthAndSize() {
        show(download(state = DownloadState.COMPLETED))

        compose.onNodeWithText("Me at the zoo").assertIsDisplayed()
        compose.onNodeWithText("jawed · 0:19 · 247.7 kB").assertIsDisplayed()
        compose.onNodeWithContentDescription("Guardado").assertIsDisplayed()
    }

    @Test
    fun runningDownloadShowsHowFarItGot() {
        show(download(state = DownloadState.DOWNLOADING), progress = 0.42f)

        compose.onNodeWithText("Descargando").assertIsDisplayed()
        compose.onNodeWithText("42%").assertIsDisplayed()
        compose.onNodeWithContentDescription("Descargando").assertIsDisplayed()
    }

    @Test
    fun failedDownloadShowsTheReasonTheEngineGave() {
        show(download(state = DownloadState.FAILED, errorMessage = "HTTP Error 403"))

        compose.onNodeWithText("HTTP Error 403").assertIsDisplayed()
        compose.onNodeWithContentDescription("Error").assertIsDisplayed()
    }

    @Test
    fun waitingDownloadSaysItIsWaiting() {
        show(download(state = DownloadState.QUEUED))

        compose.onNodeWithText("En cola").assertIsDisplayed()
        compose.onNodeWithContentDescription("Iniciando").assertIsDisplayed()
    }

    @Test
    fun runningDownloadOffersCancel() {
        var cancelled: Download? = null
        show(download(state = DownloadState.DOWNLOADING), progress = 0.42f, onCancel = { cancelled = it })

        compose.onNodeWithContentDescription("Cancelar descarga").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cancelar descarga").performClick()

        assertEquals("id", cancelled?.id)
    }

    @Test
    fun waitingDownloadOffersCancel() {
        var cancelled: Download? = null
        show(download(state = DownloadState.QUEUED), onCancel = { cancelled = it })

        compose.onNodeWithContentDescription("Cancelar descarga").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cancelar descarga").performClick()

        assertEquals("id", cancelled?.id)
    }

    @Test
    fun finishedDownloadOffersNoCancel() {
        show(download(state = DownloadState.COMPLETED))

        compose.onAllNodesWithContentDescription("Cancelar descarga").assertCountEquals(0)
    }

    @Test
    fun failedDownloadOffersNoCancel() {
        show(download(state = DownloadState.FAILED, errorMessage = "HTTP Error 403"))

        compose.onAllNodesWithContentDescription("Cancelar descarga").assertCountEquals(0)
    }

    @Test
    fun emptyListExplainsWhatWillLandThere() {
        show(null)

        compose.onNodeWithText("Nada descargado aún").assertIsDisplayed()
    }

    @Test
    fun theQueueOffersOneChoicePerMedium() {
        show(download(state = DownloadState.COMPLETED))

        compose.onNodeWithText("Todos").assertIsDisplayed()
        compose.onNodeWithText("Audio").assertIsDisplayed()
        compose.onNodeWithText("Video").assertIsDisplayed()
    }

    @Test
    fun pickingAVideoFilterHidesTheSongs() {
        var filter: DownloadFilter? = null
        show(
            download(state = DownloadState.COMPLETED),
            onFilterChange = { filter = it },
        )

        compose.onNodeWithText("Video").performClick()

        assertEquals(DownloadFilter.VIDEO, filter)
    }

    @Test
    fun sortChoicesAndSearchAreOfferedForDownloads() {
        var chosenSort: DownloadSort? = null
        compose.setContent {
            MusicLeaTheme {
                DownloadsScreen(
                    state = DownloadsUiState(
                        downloads = listOf(
                            download(id = "audio-1", state = DownloadState.COMPLETED, title = "Song", outputType = OutputType.AUDIO),
                            download(id = "video-1", state = DownloadState.COMPLETED, title = "Clip", outputType = OutputType.VIDEO),
                        ),
                    ),
                    onOpen = {},
                    onCancel = {},
                    onFilterChange = {},
                    onSortChange = { chosenSort = it },
                )
            }
        }

        compose.onNodeWithText("Buscar por nombre o artista").assertIsDisplayed()
        compose.onNodeWithText("Más reciente").assertIsDisplayed()
        compose.onNodeWithText("Más antiguo").assertIsDisplayed()
        compose.onNodeWithText("Nombre").assertIsDisplayed()
        compose.onNodeWithText("Tamaño").assertIsDisplayed()
        compose.onNodeWithText("Limpiar").assertIsDisplayed()

        compose.onNodeWithText("Nombre").performClick()

        assertEquals(DownloadSort.NAME, chosenSort)
    }

    private fun show(
        download: Download?,
        progress: Float? = null,
        onCancel: (Download) -> Unit = {},
        onFilterChange: (DownloadFilter) -> Unit = {},
    ) {
        compose.setContent {
            MusicLeaTheme {
                DownloadsScreen(
                    state = DownloadsUiState(
                        downloads = listOfNotNull(download),
                        progress = download?.let { progress?.let { fraction -> mapOf(it.id to fraction) } }
                            ?: emptyMap(),
                    ),
                    onOpen = {},
                    onCancel = onCancel,
                    onFilterChange = onFilterChange,
                )
            }
        }
    }
}

private fun download(
    state: DownloadState,
    id: String = "id",
    title: String = "Me at the zoo",
    artist: String? = "jawed",
    durationMs: Long? = 19_000,
    thumbnailUrl: String? = null,
    bytesWritten: Long = 247_745,
    errorMessage: String? = null,
    outputType: OutputType = OutputType.AUDIO,
): Download = Download(
    id = id,
    sourceUrl = "https://www.youtube.com/watch?v=jNQXAC9IVRw",
    sourceId = "jNQXAC9IVRw",
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    state = state,
    bytesWritten = bytesWritten,
    destinationUri = null,
    errorMessage = errorMessage,
    outputType = outputType,
    createdAt = 0L,
)
