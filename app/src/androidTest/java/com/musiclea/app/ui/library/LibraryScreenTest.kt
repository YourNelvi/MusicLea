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

        // The phrase is on the screen twice: once as the summary of the section and once as the
        // title of the pane that asks for the permission. The body and the action are the ones
        // only the pane carries, so they are what proves the pane is really there.
        compose.onNodeWithText(
            "MusicLea reads the videos already on this device. " +
                "Without this permission the video library stays empty.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Allow access").assertIsDisplayed()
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

    @Test
    fun tappingARowOpensItsDetails() {
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
        )

        compose.onNodeWithText("Song").performClick()

        compose.onNodeWithText("Details").assertIsDisplayed()
        compose.onNodeWithText("Size 4.0 MB").assertIsDisplayed()
        compose.onNodeWithText("content://media/external/audio/media/1").assertIsDisplayed()
    }

    @Test
    fun openingFromTheDetailsReportsTheItem() {
        var opened: Pair<String, LibraryMedium>? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onOpen = { uri, medium -> opened = uri to medium },
        )

        compose.onNodeWithText("Song").performClick()
        compose.onNodeWithText("Open").performClick()

        assertEquals("content://media/external/audio/media/1" to LibraryMedium.AUDIO, opened)
    }

    @Test
    fun sharingFromTheDetailsReportsTheItem() {
        var shared: Pair<String, LibraryMedium>? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onShare = { uri, medium -> shared = uri to medium },
        )

        compose.onNodeWithText("Song").performClick()
        compose.onNodeWithText("Share").performClick()

        assertEquals("content://media/external/audio/media/1" to LibraryMedium.AUDIO, shared)
    }

    @Test
    fun deletingAsksBeforeRemovingAnything() {
        var deleted: Pair<LibraryMedium, Long>? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onDeleteItem = { medium, id, _ -> deleted = medium to id },
        )

        compose.onNodeWithText("Song").performClick()
        compose.onNodeWithText("Delete").performClick()

        compose.onNodeWithText("Delete this track?").assertIsDisplayed()
        assertEquals(null, deleted)
    }

    @Test
    fun confirmingDeletionReportsTheItem() {
        var deleted: Pair<LibraryMedium, Long>? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onDeleteItem = { medium, id, _ -> deleted = medium to id },
        )

        compose.onNodeWithText("Song").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete").performClick()

        assertEquals(LibraryMedium.AUDIO to 1L, deleted)
    }

    @Test
    fun cancellingDeletionRemovesNothing() {
        var deleted: Pair<LibraryMedium, Long>? = null
        show(
            LibraryUiState(
                permission = LibraryPermissionState.Granted,
                hasScanned = true,
                tracks = listOf(song),
            ),
            onDeleteItem = { medium, id, _ -> deleted = medium to id },
        )

        compose.onNodeWithText("Song").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(null, deleted)
    }

    @Test
    fun aVideoDetailsShowItsResolution() {
        show(
            LibraryUiState(
                videoPermission = LibraryPermissionState.Granted,
                medium = LibraryMedium.VIDEO,
                hasScanned = true,
                videos = listOf(clip),
            ),
        )

        compose.onNodeWithText("Clip").performClick()

        compose.onNodeWithText("Resolution 1920 × 1080").assertIsDisplayed()
    }

    private fun show(
        state: LibraryUiState,
        onMediumChange: (LibraryMedium) -> Unit = {},
        onQueryChange: (String) -> Unit = {},
        onSortChange: (LibrarySort) -> Unit = {},
        onOpen: (String, LibraryMedium) -> Unit = { _, _ -> },
        onShare: (String, LibraryMedium) -> Unit = { _, _ -> },
        onDeleteItem: (LibraryMedium, Long, String) -> Unit = { _, _, _ -> },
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
                    onOpen = onOpen,
                    onShare = onShare,
                    onDeleteItem = onDeleteItem,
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
    sizeBytes = 4_194_304L,
    dateAddedMs = 1_700_000_000_000L,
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
