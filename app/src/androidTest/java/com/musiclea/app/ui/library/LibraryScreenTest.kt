package com.musiclea.app.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Draws the library with a known state, so the two sections and what each one says without its
 * permission are checked where the user reads them.
 */
@RunWith(AndroidJUnit4::class)
class LibraryScreenTest {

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
    fun theLibraryOffersOneSectionPerMedium() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                videoPermission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
        )

        compose.onNodeWithText("Audio").assertIsDisplayed()
        compose.onNodeWithText("Video").assertIsDisplayed()
    }

    @Test
    fun pickingTheVideoSectionAsksForIt() {
        var chosen: LibraryMedium? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                videoPermission = LibraryPermissionState.Granted,
            ),
            onMediumChange = { chosen = it },
        )

        compose.onNodeWithText("Video").performClick()

        assertEquals(LibraryMedium.VIDEO, chosen)
    }

    @Test
    fun theVideoSectionWithoutPermissionSaysWhatItNeeds() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                videoPermission = LibraryPermissionState.Denied,
                medium = LibraryMedium.VIDEO,
            ),
        )

        compose.onNodeWithText("Video access needed").assertIsDisplayed()
    }

    @Test
    fun aVideoShowsItsTitle() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                videoPermission = LibraryPermissionState.Granted,
                medium = LibraryMedium.VIDEO,
                hasScanned = true,
                videos = listOf(clip),
            ),
        )

        compose.onNodeWithText("Clip").assertIsDisplayed()
        compose.onNodeWithText("Channel · 1080p").assertIsDisplayed()
    }

    private fun show(
        state: LibraryUiState,
        onMediumChange: (LibraryMedium) -> Unit = {},
    ) {
        compose.setContent {
            MusicLeaTheme {
                LibraryScreen(
                    state = state,
                    onRequestPermission = {},
                    onRefresh = {},
                    onMediumChange = onMediumChange,
                )
            }
        }
    }
}

private val song = Track(
    id = 1L,
    title = "Song",
    artist = "Artist",
    album = "Album",
    durationMs = 180_000L,
    uri = "content://media/external/audio/media/1",
)

private val clip = Video(
    id = 2L,
    title = "Clip",
    artist = "Channel",
    durationMs = 60_000L,
    width = 1920,
    height = 1080,
    uri = "content://media/external/video/media/2",
)
