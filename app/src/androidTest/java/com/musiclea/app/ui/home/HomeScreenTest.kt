package com.musiclea.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.AudioStream
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.components.label
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reads the command center the way a thumb meets it: the button, the two formats and the quality
 * row, instead of only the state the view model exposes.
 */
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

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
    fun startDownloadWaitsForALink() {
        show(HomeUiState())

        compose.onNodeWithText("START DOWNLOAD").assertIsNotEnabled()
    }

    @Test
    fun startDownloadIsReadyOnceThereIsALink() {
        show(HomeUiState(url = "https://www.youtube.com/watch?v=jNQXAC9IVRw"))

        compose.onNodeWithText("START DOWNLOAD").assertIsEnabled()
    }

    @Test
    fun pasteAsksForTheClipboardInsteadOfGuessing() {
        var pastes = 0
        show(HomeUiState(), onPaste = { pastes++ })

        compose.onNodeWithText("PASTE").performClick()

        assertEquals(1, pastes)
    }

    @Test
    fun showsEveryFormatTheEngineCanProduce() {
        show(HomeUiState())

        AudioFormat.entries.forEach { format ->
            compose.onNodeWithText(format.label().uppercase()).assertIsDisplayed()
        }
    }

    @Test
    fun choosingAFormatReportsIt() {
        var chosen: AudioFormat? = null
        show(HomeUiState(), onFormatChange = { chosen = it })

        compose.onNodeWithText("M4A").performClick()

        assertEquals(AudioFormat.M4A, chosen)
    }

    @Test
    fun choosingAQualityReportsIt() {
        var chosen: AudioQuality? = null
        show(HomeUiState(), onQualityChange = { chosen = it })

        compose.onNodeWithText("160").performClick()

        assertEquals(AudioQuality.Q160, chosen)
    }

    @Test
    fun everyQualityProfileIsOfferedForBothFormats() {
        var chosen: AudioQuality? = null
        show(
            HomeUiState(options = DownloadOptions(format = AudioFormat.M4A)),
            onQualityChange = { chosen = it },
        )

        AudioQuality.entries.forEach { quality ->
            compose.onNodeWithText(quality.label()).assertIsDisplayed()
        }

        compose.onNodeWithText("192").performClick()

        assertEquals(AudioQuality.Q192, chosen)
    }

    @Test
    fun readsTheClipboardLinkTheUserCopied() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("link", "https://example.com/track"))

        assertEquals("https://example.com/track", readClipboardText(context))
    }

    @Test
    fun showsTheTrackTheLinkPointsAt() {
        show(
            HomeUiState(
                url = "https://www.youtube.com/watch?v=jNQXAC9IVRw",
                preview = ResolvedLink.Track(
                    ResolvedSource(
                        sourceId = "jNQXAC9IVRw",
                        title = "Me at the zoo",
                        artist = "jawed",
                        durationMs = 19_000L,
                        thumbnailUrl = null,
                    ),
                ),
            ),
        )

        compose.onNodeWithText("Me at the zoo").assertIsDisplayed()
        compose.onNodeWithText("jawed").assertIsDisplayed()
        compose.onNodeWithText("0:19").assertIsDisplayed()
    }

    @Test
    fun drawsNoTrackWhileTheLinkIsUnread() {
        show(HomeUiState(url = "https://www.youtube.com/watch?v=jNQXAC9IVRw"))

        compose.onNodeWithText("Me at the zoo").assertDoesNotExist()
    }

    @Test
    fun opensInAudioWithItsCommandCenter() {
        show(HomeUiState())

        compose.onNodeWithContentDescription("Download audio").assertIsSelected()
        compose.onNodeWithContentDescription("Video downloads, coming next").assertIsNotSelected()
        // The column scrolls, so the action is reached the way a thumb reaches it: scrolled
        // into view and then required to be on screen, whatever the device height.
        compose.onNodeWithText("START DOWNLOAD").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("QUALITY").performScrollTo().assertIsDisplayed()
        AudioFormat.entries.forEach { format ->
            compose.onNodeWithText(format.label().uppercase()).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun videoSaysItIsNextInsteadOfOfferingAField() {
        show(HomeUiState())

        compose.onNodeWithText("VIDEO").performClick()

        compose.onNodeWithContentDescription("Video downloads, coming next").assertIsSelected()
        compose.onNodeWithContentDescription("Download audio").assertIsNotSelected()
        compose.onNodeWithText(
            "YouTube, TikTok, Instagram and Facebook videos will get their own section. " +
                "Switch back to AUDIO for everything that works today.",
        ).assertExists()
        compose.onNodeWithText("START DOWNLOAD").assertDoesNotExist()
        compose.onNodeWithText("Paste a link").assertDoesNotExist()
        compose.onNodeWithText("QUALITY").assertDoesNotExist()
        AudioFormat.entries.forEach { format ->
            compose.onNodeWithText(format.label().uppercase()).assertDoesNotExist()
        }
    }

    @Test
    fun goingBackToAudioRestoresTheLinkConsole() {
        show(HomeUiState())

        compose.onNodeWithText("VIDEO").performClick()
        compose.onNodeWithText("AUDIO").performClick()

        compose.onNodeWithContentDescription("Download audio").assertIsSelected()
        compose.onNodeWithText("Paste a link").assertIsDisplayed()
        compose.onNodeWithText("START DOWNLOAD").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("QUALITY").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aSlowReadSaysItIsReading() {
        show(HomeUiState(url = "https://youtu.be/jNQXAC9IVRw", previewReading = true))

        compose.onNodeWithText("Reading the link…").assertExists()
        compose.onNodeWithText("START DOWNLOAD").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun videoStaysSelectedWhenTheStateChanges() {
        val state = mutableStateOf(HomeUiState())
        compose.setContent {
            MusicLeaTheme(darkTheme = true) {
                HomeScreen(
                    state = state.value,
                    onUrlChange = {},
                    onPaste = {},
                    onDownload = {},
                    onCancel = {},
                    onFormatChange = {},
                    onQualityChange = {},
                    onStreamChange = {},
                    onOpenSettings = {},
                )
            }
        }

        compose.onNodeWithText("VIDEO").performClick()
        state.value = HomeUiState(
            url = "https://youtu.be/jNQXAC9IVRw",
            rejection = "That link cannot be read.",
        )

        compose.onNodeWithContentDescription("Video downloads, coming next").assertIsSelected()
        compose.onNodeWithText("Video downloads are next").assertIsDisplayed()
        compose.onNodeWithText("That link cannot be read.").assertDoesNotExist()
        compose.onNodeWithText("START DOWNLOAD").assertDoesNotExist()
    }

    @Test
    fun showsTheAudioStreamsTheSourceOffers() {
        var chosen: String? = "251"
        show(
            HomeUiState(preview = previewWithStreams()),
            onStreamChange = { chosen = it },
        )

        compose.onNodeWithText("OPUS · 142 kbps").assertIsDisplayed()
        compose.onNodeWithText("AAC · 130 kbps").performClick()

        assertEquals("140", chosen)
    }

    @Test
    fun autoLeavesTheStreamToTheEngine() {
        var chosen: String? = "251"
        show(
            HomeUiState(preview = previewWithStreams(), chosenStreamId = "251"),
            onStreamChange = { chosen = it },
        )

        compose.onNodeWithText("AUTO").performClick()

        assertNull(chosen)
    }

    @Test
    fun hidesTheStreamsWhenTheSettingIsOff() {
        show(
            HomeUiState(
                preview = previewWithStreams(),
                options = DownloadOptions(askQualityOnPaste = false),
            ),
        )

        compose.onNodeWithText("AUTO").assertDoesNotExist()
        compose.onNodeWithText("OPUS · 142 kbps").assertDoesNotExist()
    }

    private fun previewWithStreams() = ResolvedLink.Track(
        ResolvedSource(
            sourceId = "source-1",
            title = "Song",
            artist = "Artist",
            durationMs = 222_000L,
            thumbnailUrl = null,
            audioStreams = listOf(
                AudioStream("251", "opus", 142),
                AudioStream("140", "aac", 130),
            ),
        ),
    )

    private fun show(
        state: HomeUiState,
        onPaste: () -> Unit = {},
        onFormatChange: (AudioFormat) -> Unit = {},
        onQualityChange: (AudioQuality) -> Unit = {},
        onStreamChange: (String?) -> Unit = {},
    ) {
        compose.setContent {
            MusicLeaTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    onUrlChange = {},
                    onPaste = onPaste,
                    onDownload = {},
                    onCancel = {},
                    onFormatChange = onFormatChange,
                    onQualityChange = onQualityChange,
                    onStreamChange = onStreamChange,
                    onOpenSettings = {},
                )
            }
        }
    }
}
