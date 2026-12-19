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
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.components.label
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

        compose.onNodeWithText("INICIAR DESCARGA").assertIsNotEnabled()
    }

    @Test
    fun aSharedLinkIsConfirmedBeforeItEntersTheField() {
        var accepted: String? = null
        var dismissed = 0
        compose.setContent {
            MusicLeaTheme {
                SharedLinkDialog(
                    link = "https://youtu.be/abc",
                    onAccept = { accepted = "https://youtu.be/abc" },
                    onDismiss = { dismissed++ },
                )
            }
        }

        compose.onNodeWithText("¿Abrir enlace compartido?").assertIsDisplayed()
        compose.onNodeWithText("https://youtu.be/abc").assertIsDisplayed()
        compose.onNodeWithText("No se descargará nada hasta que toques INICIAR DESCARGA.").assertIsDisplayed()
        compose.onNodeWithText("Usar enlace").performClick()

        assertEquals("https://youtu.be/abc", accepted)
        assertEquals(0, dismissed)
    }

    @Test
    fun cancellingASharedLinkLeavesTheFieldAlone() {
        var accepted = 0
        var dismissed = 0
        compose.setContent {
            MusicLeaTheme {
                SharedLinkDialog(
                    link = "https://youtu.be/abc",
                    onAccept = { accepted++ },
                    onDismiss = { dismissed++ },
                )
            }
        }

        compose.onNodeWithText("Cancelar").performClick()

        assertEquals(0, accepted)
        assertEquals(1, dismissed)
    }

    @Test
    fun startDownloadIsReadyOnceThereIsALink() {
        show(HomeUiState(url = "https://www.youtube.com/watch?v=jNQXAC9IVRw"))

        compose.onNodeWithText("INICIAR DESCARGA").assertIsEnabled()
    }

    @Test
    fun pasteAsksForTheClipboardInsteadOfGuessing() {
        var pastes = 0
        show(HomeUiState(), onPaste = { pastes++ })

        compose.onNodeWithText("PEGAR").performClick()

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
        showSwitchable(HomeUiState())

        compose.onNodeWithContentDescription("Descargar música").assertIsSelected()
        compose.onNodeWithContentDescription("Buscar y descargar").assertIsNotSelected()
        // The column scrolls, so the action is reached the way a thumb reaches it: scrolled
        // into view and then required to be on screen, whatever the device height.
        compose.onNodeWithText("INICIAR DESCARGA").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("CALIDAD").performScrollTo().assertIsDisplayed()
        AudioFormat.entries.forEach { format ->
            compose.onNodeWithText(format.label().uppercase()).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun videoOffersItsOwnCommandCenter() {
        showSwitchable(HomeUiState())

        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithContentDescription("Buscar y descargar").assertIsSelected()
        compose.onNodeWithContentDescription("Descargar música").assertIsNotSelected()
        compose.onNodeWithText("Pega un enlace").assertIsDisplayed()
        compose.onNodeWithText("INICIAR DESCARGA").performScrollTo().assertIsDisplayed()
        // The audio choices decide what a song is, and none of them decides what a video is.
        compose.onNodeWithText("CALIDAD").assertDoesNotExist()
        AudioFormat.entries.forEach { format ->
            compose.onNodeWithText(format.label().uppercase()).assertDoesNotExist()
        }
    }

    @Test
    fun videoListsTheQualitiesTheSourceOffers() {
        var chosen: VideoQuality? = null
        showSwitchable(
            HomeUiState(
                preview = previewWithVideo(),
                videoQualities = videoQualities(),
                selectedVideoQuality = videoQualities().first(),
            ),
            onVideoQualityChange = { chosen = it },
        )
        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithText("CALIDAD DE VIDEO").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("720p").performScrollTo().performClick()

        assertEquals("136", chosen?.formatId)
    }

    @Test
    fun videoOffersDownloadingAudioInstead() {
        var downloadedAudio = false
        showSwitchable(
            HomeUiState(url = "https://www.youtube.com/watch?v=jNQXAC9IVRw"),
            onDownloadAudio = { downloadedAudio = true },
        )
        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithText("DESCARGAR SOLO AUDIO").performScrollTo().performClick()

        assertTrue(downloadedAudio)
    }

    @Test
    fun playlistDialogLetsTheUserDownloadSelectedOrAllTracks() {
        var downloadedSelected = false
        var downloadedAll = false
        val selected = mutableStateOf(setOf("a", "b"))
        val playlist = ResolvedPlaylist(
            title = "Road Trip",
            entries = listOf(
                PlaylistEntry(1, "a", "https://youtu.be/a", "First Song", "Artist", 120_000L),
                PlaylistEntry(2, "b", "https://youtu.be/b", "Second Song", "Artist", 150_000L),
            ),
        )
        compose.setContent {
            MusicLeaTheme(darkTheme = true) {
                PlaylistSelectionDialog(
                    playlist = playlist,
                    selectedIds = selected.value,
                    onToggleEntry = { id ->
                        selected.value = if (id in selected.value) selected.value - id else selected.value + id
                    },
                    onSelectAll = { selected.value = setOf("a", "b") },
                    onClearAll = { selected.value = emptySet() },
                    onDownloadSelected = { downloadedSelected = true },
                    onDownloadAll = { downloadedAll = true },
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Road Trip").assertIsDisplayed()
        compose.onNodeWithText("2 de 2 seleccionadas").assertIsDisplayed()
        compose.onNodeWithText("Descargar todas (2)").assertIsDisplayed()

        compose.onNodeWithText("2. Second Song").performClick()

        compose.onNodeWithText("1 de 2 seleccionadas").assertIsDisplayed()
        compose.onNodeWithText("Descargar (1)").performClick()
        assertTrue(downloadedSelected)

        compose.onNodeWithText("Todas (2)").performClick()
        assertTrue(downloadedAll)
    }

    @Test
    fun goingBackToAudioRestoresTheLinkConsole() {
        showSwitchable(HomeUiState())

        compose.onNodeWithText("BUSCAR").performClick()
        compose.onNodeWithText("MÚSICA").performClick()

        compose.onNodeWithContentDescription("Descargar música").assertIsSelected()
        compose.onNodeWithText("Pega un enlace de YouTube Music").assertIsDisplayed()
        compose.onNodeWithText("INICIAR DESCARGA").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("CALIDAD").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aSlowReadSaysItIsReading() {
        show(HomeUiState(url = "https://youtu.be/jNQXAC9IVRw", previewReading = true))

        compose.onNodeWithText("Leyendo el enlace…").assertExists()
        compose.onNodeWithText("INICIAR DESCARGA").performScrollTo().assertIsDisplayed()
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
                    onModeChange = { state.value = state.value.copy(mode = it) },
                    onVideoQualityChange = {},
                    onOpenSettings = {},
                )
            }
        }

        compose.onNodeWithText("BUSCAR").performClick()
        state.value = state.value.copy(
            url = "https://youtu.be/jNQXAC9IVRw",
            rejection = "That link cannot be read.",
        )

        // The section the user picked belongs to the screen, so a new state does not throw it
        // away: the video field is still the one on screen.
        compose.onNodeWithContentDescription("Buscar y descargar").assertIsSelected()
        compose.onNodeWithText("That link cannot be read.").assertIsDisplayed()
        compose.onNodeWithText("INICIAR DESCARGA").performScrollTo().assertIsDisplayed()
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

    @Test
    fun videoListsTheSubtitlesTheSourceOffers() {
        var chosen: String? = "en"
        showSwitchable(
            HomeUiState(
                preview = previewWithVideo(),
                videoQualities = videoQualities(),
                subtitles = listOf(
                    SubtitleTrack("en", "English", listOf("vtt"), automatic = false),
                    SubtitleTrack("es", null, listOf("vtt"), automatic = true),
                ),
                selectedSubtitleLanguage = "en",
                subtitlesListed = true,
            ),
            onSubtitleChange = { chosen = it },
        )
        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithText("SUBTÍTULOS").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("English").performScrollTo().assertIsSelected()
        compose.onNodeWithText("es (auto)").performScrollTo().performClick()
        assertEquals("es", chosen)
        compose.onNodeWithText("Desactivado").performScrollTo().performClick()
        assertNull(chosen)
    }

    @Test
    fun videoAsksBeforeListingSubtitles() {
        var listed = 0
        showSwitchable(
            HomeUiState(
                preview = previewWithVideo(),
                videoQualities = videoQualities(),
            ),
            onListSubtitles = { listed++ },
        )
        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithText("Buscar subtítulos").performScrollTo().performClick()

        assertEquals(1, listed)
    }

    @Test
    fun hidesTheSubtitlesWhenTheSettingIsOff() {
        showSwitchable(
            HomeUiState(
                preview = previewWithVideo(),
                videoQualities = videoQualities(),
                options = DownloadOptions(downloadSubtitles = false),
            ),
        )
        compose.onNodeWithText("BUSCAR").performClick()

        compose.onNodeWithText("SUBTÍTULOS").assertDoesNotExist()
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

    /** A link that carries an image track, as the engine reported it. */
    private fun previewWithVideo() = ResolvedLink.Track(
        ResolvedSource(
            sourceId = "source-1",
            title = "Clip",
            artist = "Artist",
            durationMs = 222_000L,
            thumbnailUrl = null,
            videoQualities = videoQualities(),
        ),
    )

    private fun videoQualities() = listOf(
        VideoQuality("137", 1080, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
        VideoQuality("136", 720, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
        VideoQuality("135", 480, "mp4", hasVideo = true, hasAudio = false, sizeBytes = null),
    )

    @Test
    fun aSessionNoticeOffersTheImportForItsService() {
        var imports = 0
        show(
            HomeUiState(
                url = "https://www.instagram.com/p/abc/",
                sessionNotice = "This content needs a session",
                sessionService = CookieStoreId.INSTAGRAM,
            ),
            onImportCookies = { imports++ },
        )

        compose.onNodeWithText("Importar cookies para Instagram").performScrollTo().performClick()

        assertEquals(1, imports)
    }

    @Test
    fun aSessionNoticeWithoutAServiceOffersNoImport() {
        show(
            HomeUiState(
                url = "https://example.com/clip",
                sessionNotice = "This content needs a session",
            ),
        )

        compose.onNodeWithText("Importar cookies", substring = true).assertDoesNotExist()
    }

    private fun show(
        state: HomeUiState,
        onPaste: () -> Unit = {},
        onFormatChange: (AudioFormat) -> Unit = {},
        onQualityChange: (AudioQuality) -> Unit = {},
        onStreamChange: (String?) -> Unit = {},
        onVideoQualityChange: (VideoQuality) -> Unit = {},
        onImportCookies: () -> Unit = {},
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
                    onModeChange = {},
                    onVideoQualityChange = onVideoQualityChange,
                    onOpenSettings = {},
                    onImportCookies = onImportCookies,
                )
            }
        }
    }

    /**
     * The screen with a live mode, so the switch really changes the section.
     *
     * The mode belongs to the state, exactly as it does in the app: the section the user picked
     * survives the screen being rebuilt.
     */
    private fun showSwitchable(
        state: HomeUiState,
        onVideoQualityChange: (VideoQuality) -> Unit = {},
        onDownloadAudio: () -> Unit = {},
        onListSubtitles: () -> Unit = {},
        onSubtitleChange: (String?) -> Unit = {},
    ) {
        val current = mutableStateOf(state)
        compose.setContent {
            MusicLeaTheme(darkTheme = true) {
                HomeScreen(
                    state = current.value,
                    onUrlChange = {},
                    onPaste = {},
                    onDownload = {},
                    onDownloadAudio = onDownloadAudio,
                    onCancel = {},
                    onFormatChange = {},
                    onQualityChange = {},
                    onStreamChange = {},
                    onModeChange = { current.value = current.value.copy(mode = it) },
                    onVideoQualityChange = onVideoQualityChange,
                    onOpenSettings = {},
                    onListSubtitles = onListSubtitles,
                    onSubtitleChange = onSubtitleChange,
                )
            }
        }
    }
}
