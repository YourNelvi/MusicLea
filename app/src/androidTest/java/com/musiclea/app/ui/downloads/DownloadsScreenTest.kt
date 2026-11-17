package com.musiclea.app.ui.downloads

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.theme.MusicLeaTheme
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
        compose.onNodeWithContentDescription("Saved").assertIsDisplayed()
    }

    @Test
    fun runningDownloadShowsHowFarItGot() {
        show(download(state = DownloadState.RUNNING), progress = 0.42f)

        compose.onNodeWithText("Downloading · 42%").assertIsDisplayed()
        compose.onNodeWithContentDescription("Downloading").assertIsDisplayed()
    }

    @Test
    fun failedDownloadShowsTheReasonTheEngineGave() {
        show(download(state = DownloadState.FAILED, errorMessage = "HTTP Error 403"))

        compose.onNodeWithText("HTTP Error 403").assertIsDisplayed()
        compose.onNodeWithContentDescription("Failed").assertIsDisplayed()
    }

    @Test
    fun waitingDownloadSaysItIsWaiting() {
        show(download(state = DownloadState.QUEUED))

        compose.onNodeWithText("Waiting to start").assertIsDisplayed()
        compose.onNodeWithContentDescription("Starting").assertIsDisplayed()
    }

    @Test
    fun emptyListExplainsWhatWillLandThere() {
        show(null)

        compose.onNodeWithText("Nothing downloaded yet").assertIsDisplayed()
    }

    private fun show(download: Download?, progress: Float? = null) {
        compose.setContent {
            MusicLeaTheme {
                DownloadsScreen(
                    state = DownloadsUiState(
                        downloads = listOfNotNull(download),
                        progress = download?.let { progress?.let { fraction -> mapOf(it.id to fraction) } }
                            ?: emptyMap(),
                    ),
                    onOpen = {},
                )
            }
        }
    }
}

private fun download(
    state: DownloadState,
    title: String = "Me at the zoo",
    artist: String? = "jawed",
    durationMs: Long? = 19_000,
    thumbnailUrl: String? = null,
    bytesWritten: Long = 247_745,
    errorMessage: String? = null,
): Download = Download(
    id = "id",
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
    createdAt = 0L,
)
