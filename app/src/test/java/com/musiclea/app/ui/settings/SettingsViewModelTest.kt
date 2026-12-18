package com.musiclea.app.ui.settings

import com.musiclea.app.data.download.FakeDownloadEngine
import com.musiclea.app.data.download.FakeDownloadRepository
import com.musiclea.app.data.engine.FakeCookieStore
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadErrorCode
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.session.AuthMethod
import com.musiclea.app.domain.session.AuthStatus
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val engine = FakeDownloadEngine()
    private val settings = FakeDownloadSettings()
    private val cookies = FakeCookieStore()
    private val repository = FakeDownloadRepository()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the bundled engine reports no version`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)

        assertNull(viewModel.uiState.value.engineVersion)
    }

    @Test
    fun `a chosen format is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onFormatChange(AudioFormat.M4A)
        advanceUntilIdle()

        assertEquals(AudioFormat.M4A, settings.current().format)
        assertEquals(AudioFormat.M4A, states.last().downloadOptions.format)
    }

    @Test
    fun `an update that installs a new engine says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.Updated
        engine.engineVersion = "2026.01.01"
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals("El motor de descargas se actualizó", states.last().message)
        assertEquals("2026.01.01", states.last().engineVersion)
    }

    @Test
    fun `an engine that is already current says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.AlreadyCurrent
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals(
            "El motor de descargas ya está actualizado",
            states.last().message,
        )
    }

    @Test
    fun `a failed update shows the reason`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.Failed("The release API is rate limited")
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals("The release API is rate limited", states.last().message)
    }

    @Test
    fun `the update is asked for only once while one is running`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        engine.updateGate = gate
        engine.updateResult = EngineUpdate.Updated
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        observe(viewModel)

        viewModel.onUpdateEngine()
        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals(1, engine.updateCount)

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `every download choice is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onAskQualityChange(false)
        viewModel.onEmbedCoverChange(false)
        viewModel.onCropCoverChange(false)
        viewModel.onCleanJunkTagsChange(false)
        viewModel.onCleanTitleChange(false)
        viewModel.onCleanFileNameChange(true)
        viewModel.onDuplicatePolicyChange(DuplicatePolicy.KEEP_BOTH)
        viewModel.onFolderLayoutChange(FolderLayout.ARTIST_ALBUM)
        viewModel.onNamePatternChange(NamePattern.INDEX_TITLE)
        advanceUntilIdle()

        val stored = settings.current()
        assertFalse(stored.askQualityOnPaste)
        assertFalse(stored.embedCover)
        assertFalse(stored.cropCover)
        assertFalse(stored.cleanJunkTags)
        assertFalse(stored.cleanTitle)
        assertTrue(stored.cleanFileName)
        assertEquals(DuplicatePolicy.KEEP_BOTH, stored.duplicatePolicy)
        assertEquals(FolderLayout.ARTIST_ALBUM, stored.folderLayout)
        assertEquals(NamePattern.INDEX_TITLE, stored.namePattern)

        val shown = states.last().downloadOptions
        assertEquals(DuplicatePolicy.KEEP_BOTH, shown.duplicatePolicy)
        assertEquals(FolderLayout.ARTIST_ALBUM, shown.folderLayout)
        assertEquals(NamePattern.INDEX_TITLE, shown.namePattern)
        assertFalse(shown.askQualityOnPaste)
        assertTrue(shown.cleanFileName)
    }

    @Test
    fun `an imported jar reports how many cookies it holds`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(42)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        assertEquals(42, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals("42 cookies importadas", states.last().sessionMessage)
        assertEquals(1, cookies.importCount)
        assertEquals(CookieStoreId.INSTAGRAM, cookies.lastImportId)
    }

    @Test
    fun `a file that is not a jar says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.NotNetscape
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.TIKTOK, "nothing")
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.TIKTOK))
        assertEquals("Ese archivo no es un cookies.txt en formato Netscape", states.last().sessionMessage)
    }

    @Test
    fun `a file the picker could not read says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.FACEBOOK, null)
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.FACEBOOK))
        assertEquals("No se pudo leer el archivo", states.last().sessionMessage)
        assertEquals(0, cookies.importCount)
    }

    @Test
    fun `a jar the device could not store reports the reason`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Failed("The cookies could not be stored")
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.REDDIT, "jar")
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.REDDIT))
        assertEquals("The cookies could not be stored", states.last().sessionMessage)
    }

    @Test
    fun `removing the jar empties the count`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(7)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        viewModel.onClearCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals("Cookies eliminadas", states.last().sessionMessage)
        assertEquals(1, cookies.clearCount)
        assertEquals(listOf(CookieStoreId.INSTAGRAM), cookies.clearedIds)
    }

    @Test
    fun `importing for one service leaves the others alone`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        cookies.importResult = CookieImport.Imported(5)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        cookies.importResult = CookieImport.Imported(3)
        viewModel.onImportCookies(CookieStoreId.TIKTOK, "jar")
        advanceUntilIdle()

        assertEquals(5, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals(3, states.last().cookieCount(CookieStoreId.TIKTOK))
        assertEquals(0, states.last().cookieCount(CookieStoreId.FACEBOOK))

        viewModel.onClearCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals(3, states.last().cookieCount(CookieStoreId.TIKTOK))
        assertEquals(listOf(CookieStoreId.INSTAGRAM), cookies.clearedIds)
    }

    @Test
    fun `the status lists every service with its display name`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)

        assertEquals(
            CookieStoreId.entries.map { it.displayName },
            viewModel.uiState.value.accounts.map { it.label },
        )
    }

    @Test
    fun `a service without a jar says no session is configured`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)

        val account = viewModel.uiState.value.account(CookieStoreId.YOUTUBE)

        assertEquals(AuthStatus.NOT_CONFIGURED, account.status)
        assertEquals(AuthMethod.NONE, account.method)
        assertEquals("Sin sesión configurada", account.statusLabel)
        assertEquals("NONE", account.methodLabel)
    }

    @Test
    fun `an imported jar says the cookies are imported`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        val account = states.last().account(CookieStoreId.INSTAGRAM)
        assertEquals(AuthStatus.CONNECTED, account.status)
        assertEquals(AuthMethod.COOKIES, account.method)
        assertEquals("Cookies importadas", account.statusLabel)
        assertEquals("COOKIES", account.methodLabel)
        assertEquals(3, account.cookieCount)
    }

    @Test
    fun `a jar the engine cannot read says the session is not valid`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        cookies.formatValid = false
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        val account = states.last().account(CookieStoreId.INSTAGRAM)
        assertEquals(AuthStatus.INVALID, account.status)
        assertEquals("Sesión no válida", account.statusLabel)
    }

    @Test
    fun `a failed attempt that says the session expired marks that service only`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        repository.publish(listOf(failedDownload(CookieStoreId.INSTAGRAM, DownloadErrorCode.AUTH_EXPIRED)))
        advanceUntilIdle()

        assertEquals(AuthStatus.EXPIRED, states.last().account(CookieStoreId.INSTAGRAM).status)
        assertEquals("La sesión puede haber expirado", states.last().account(CookieStoreId.INSTAGRAM).statusLabel)
        assertEquals(AuthStatus.NOT_CONFIGURED, states.last().account(CookieStoreId.TIKTOK).status)
    }

    @Test
    fun `a jar imported after the failure is not marked as expired`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        repository.publish(listOf(failedDownload(CookieStoreId.INSTAGRAM, DownloadErrorCode.AUTH_EXPIRED)))
        advanceUntilIdle()
        cookies.importTime = FAILED_AT + 1
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        assertEquals(AuthStatus.CONNECTED, states.last().account(CookieStoreId.INSTAGRAM).status)
    }

    @Test
    fun `a failure that is not about the session leaves the status alone`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        repository.publish(listOf(failedDownload(CookieStoreId.INSTAGRAM, DownloadErrorCode.NETWORK_ERROR)))
        advanceUntilIdle()

        assertEquals(AuthStatus.CONNECTED, states.last().account(CookieStoreId.INSTAGRAM).status)
    }

    @Test
    fun `no service offers an account connection`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)

        assertTrue(viewModel.uiState.value.accounts.none { it.oauthSupported })
    }

    @Test
    fun `validating the format says whether the jar can be read`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onValidateCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()
        assertEquals("No hay cookies para validar", states.last().sessionMessage)

        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()
        viewModel.onValidateCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()
        assertEquals("El archivo de cookies es válido", states.last().sessionMessage)

        cookies.formatValid = false
        viewModel.onValidateCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()
        assertEquals("No se puede leer el archivo de cookies", states.last().sessionMessage)
    }

    @Test
    fun `deleting the cookies of one service leaves the others`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(3)
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        viewModel.onImportCookies(CookieStoreId.TIKTOK, "jar")
        advanceUntilIdle()

        viewModel.onClearCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()

        assertEquals(AuthStatus.NOT_CONFIGURED, states.last().account(CookieStoreId.INSTAGRAM).status)
        assertEquals(AuthStatus.CONNECTED, states.last().account(CookieStoreId.TIKTOK).status)
    }

    /**
     * A download that failed the way a refused session fails.
     *
     * The row keeps the sentence the app showed, which is what the settings screen reads back.
     */
    private fun failedDownload(id: CookieStoreId, code: DownloadErrorCode): Download = Download(
        id = "download-1",
        sourceUrl = when (id) {
            CookieStoreId.YOUTUBE_MUSIC -> "https://music.youtube.com/watch?v=1"
            CookieStoreId.YOUTUBE -> "https://www.youtube.com/watch?v=1"
            CookieStoreId.FACEBOOK -> "https://www.facebook.com/watch?v=1"
            CookieStoreId.TIKTOK -> "https://www.tiktok.com/@someone/video/1"
            CookieStoreId.INSTAGRAM -> "https://www.instagram.com/reel/1"
            CookieStoreId.PINTEREST -> "https://www.pinterest.com/pin/1"
            CookieStoreId.X -> "https://x.com/someone/status/1"
            CookieStoreId.REDDIT -> "https://www.reddit.com/r/someone/comments/1"
            CookieStoreId.VIMEO -> "https://vimeo.com/1"
        },
        sourceId = null,
        title = "Title",
        artist = null,
        durationMs = null,
        thumbnailUrl = null,
        state = DownloadState.FAILED,
        bytesWritten = 0,
        destinationUri = null,
        errorMessage = code.message,
        warning = null,
        createdAt = FAILED_AT,
    )

    private fun SettingsUiState.account(id: CookieStoreId): AccountUiState =
        accounts.first { it.id == id }

    private fun SettingsUiState.cookieCount(id: CookieStoreId): Int =
        account(id).cookieCount

    /**
     * Watches the state of the screen while the action runs.
     *
     * The state only flows while something is watching it, so reading the value once is not
     * enough to see what the action did.
     */
    @Test
    fun `the video ceiling starts at 1080p`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)

        assertEquals(ResolutionCap.P1080, viewModel.uiState.value.downloadOptions.resolutionCap)
    }

    @Test
    fun `the maximum simultaneous downloads is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onMaxConcurrentDownloadsChange(MaxConcurrentDownloads.THREE)

        assertEquals(MaxConcurrentDownloads.THREE, settings.current().maxConcurrentDownloads)
        assertEquals(
            MaxConcurrentDownloads.THREE,
            states.last().downloadOptions.maxConcurrentDownloads,
        )
    }

    @Test
    fun `the video ceiling is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        viewModel.onResolutionCapChange(ResolutionCap.P720)

        assertEquals(ResolutionCap.P720, settings.current().resolutionCap)
        assertEquals(ResolutionCap.P720, states.last().downloadOptions.resolutionCap)
    }

    @Test
    fun `the subtitles setting starts on and is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies, repository)
        val states = observe(viewModel)

        assertTrue(viewModel.uiState.value.downloadOptions.downloadSubtitles)

        viewModel.onDownloadSubtitlesChange(false)

        assertFalse(settings.current().downloadSubtitles)
        assertFalse(states.last().downloadOptions.downloadSubtitles)
    }

    private fun TestScope.observe(viewModel: SettingsViewModel): List<SettingsUiState> {
        val states = mutableListOf<SettingsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states.add(it) }
        }
        return states
    }

    private companion object {
        /** When the failed attempt happened, after the jar it used. */
        const val FAILED_AT = 2_000L
    }
}
