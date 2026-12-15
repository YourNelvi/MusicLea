package com.musiclea.app.ui.settings

import com.musiclea.app.data.download.FakeDownloadEngine
import com.musiclea.app.data.engine.FakeCookieStore
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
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

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the bundled engine reports no version`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies)

        assertNull(viewModel.uiState.value.engineVersion)
    }

    @Test
    fun `a chosen format is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies)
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
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals("The download engine was updated", states.last().message)
        assertEquals("2026.01.01", states.last().engineVersion)
    }

    @Test
    fun `an engine that is already current says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.AlreadyCurrent
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals(
            "The download engine is already up to date",
            states.last().message,
        )
    }

    @Test
    fun `a failed update shows the reason`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.Failed("The release API is rate limited")
        val viewModel = SettingsViewModel(engine, settings, cookies)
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
        val viewModel = SettingsViewModel(engine, settings, cookies)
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
        val viewModel = SettingsViewModel(engine, settings, cookies)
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
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        assertEquals(42, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals("42 cookies imported", states.last().cookieMessage)
        assertEquals(1, cookies.importCount)
        assertEquals(CookieStoreId.INSTAGRAM, cookies.lastImportId)
    }

    @Test
    fun `a file that is not a jar says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.NotNetscape
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.TIKTOK, "nothing")
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.TIKTOK))
        assertEquals("That file is not a Netscape cookies.txt", states.last().cookieMessage)
    }

    @Test
    fun `a file the picker could not read says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.FACEBOOK, null)
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.FACEBOOK))
        assertEquals("The file could not be read", states.last().cookieMessage)
        assertEquals(0, cookies.importCount)
    }

    @Test
    fun `a jar the device could not store reports the reason`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Failed("The cookies could not be stored")
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)

        viewModel.onImportCookies(CookieStoreId.REDDIT, "jar")
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.REDDIT))
        assertEquals("The cookies could not be stored", states.last().cookieMessage)
    }

    @Test
    fun `removing the jar empties the count`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        cookies.importResult = CookieImport.Imported(7)
        val viewModel = SettingsViewModel(engine, settings, cookies)
        val states = observe(viewModel)
        viewModel.onImportCookies(CookieStoreId.INSTAGRAM, "jar")
        advanceUntilIdle()

        viewModel.onClearCookies(CookieStoreId.INSTAGRAM)
        advanceUntilIdle()

        assertEquals(0, states.last().cookieCount(CookieStoreId.INSTAGRAM))
        assertEquals("Cookies removed", states.last().cookieMessage)
        assertEquals(1, cookies.clearCount)
        assertEquals(listOf(CookieStoreId.INSTAGRAM), cookies.clearedIds)
    }

    @Test
    fun `importing for one service leaves the others alone`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings, cookies)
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
        val viewModel = SettingsViewModel(engine, settings, cookies)

        assertEquals(
            CookieStoreId.entries.map { it.displayName },
            viewModel.uiState.value.cookieServices.map { it.label },
        )
    }

    private fun SettingsUiState.cookieCount(id: CookieStoreId): Int =
        cookieServices.first { it.id == id }.cookieCount

    /**
     * Watches the state of the screen while the action runs.
     *
     * The state only flows while something is watching it, so reading the value once is not
     * enough to see what the action did.
     */
    private fun TestScope.observe(viewModel: SettingsViewModel): List<SettingsUiState> {
        val states = mutableListOf<SettingsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states.add(it) }
        }
        return states
    }
}
