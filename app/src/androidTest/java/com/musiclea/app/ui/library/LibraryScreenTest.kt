package com.musiclea.app.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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

    @Test
    fun theSearchNarrowsTheVisibleRows() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song, otherSong),
                query = "tear",
            ),
        )

        compose.onNodeWithText("Teardrop").assertIsDisplayed()
        compose.onNodeWithText("Midnight City").assertDoesNotExist()
    }

    @Test
    fun typingInTheSearchFieldReportsTheQuery() {
        var typed: String? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onQueryChange = { typed = it },
        )

        compose.onNode(hasSetTextAction()).performTextInput("tear")

        assertEquals("tear", typed)
    }

    @Test
    fun choosingAnOrderReportsIt() {
        var chosen: LibrarySort? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onSortChange = { chosen = it },
        )

        compose.onNodeWithText("Size").performClick()

        assertEquals(LibrarySort.SIZE, chosen)
    }

    @Test
    fun aQueryThatHidesEverythingSaysSo() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
                query = "zzz",
            ),
        )

        compose.onNodeWithText("No matches").assertIsDisplayed()
    }

    private fun show(
        state: LibraryUiState,
        onMediumChange: (LibraryMedium) -> Unit = {},
        onQueryChange: (String) -> Unit = {},
        onSortChange: (LibrarySort) -> Unit = {},
    ) {
        compose.setContent {
            MusicLeaTheme {
                LibraryScreen(
                    state = state,
                    onRequestPermission = {},
                    onRefresh = {},
                    onMediumChange = onMediumChange,
                    onQueryChange = onQueryChange,
                    onSortChange = onSortChange,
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

private val otherSong = Track(
    id = 2L,
    title = "Teardrop",
    artist = "Massive Attack",
    album = "Mezzanine",
    durationMs = 330_000L,
    uri = "content://media/external/audio/media/2",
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
