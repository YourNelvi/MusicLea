package com.musiclea.app.ui.settings

import com.musiclea.app.data.download.FakeDownloadEngine
import com.musiclea.app.data.settings.FakeDownloadSettings
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.EngineUpdate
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
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val engine = FakeDownloadEngine()
    private val settings = FakeDownloadSettings()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the bundled engine reports no version`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings)

        assertNull(viewModel.uiState.value.engineVersion)
    }

    @Test
    fun `a chosen format is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = SettingsViewModel(engine, settings)
        val states = observe(viewModel)

        viewModel.onFormatChange(AudioFormat.FLAC)
        advanceUntilIdle()

        assertEquals(AudioFormat.FLAC, settings.current().format)
        assertEquals(AudioFormat.FLAC, states.last().downloadOptions.format)
    }

    @Test
    fun `an update that installs a new engine says so`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        engine.updateResult = EngineUpdate.Updated
        engine.engineVersion = "2026.01.01"
        val viewModel = SettingsViewModel(engine, settings)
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
        val viewModel = SettingsViewModel(engine, settings)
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
        val viewModel = SettingsViewModel(engine, settings)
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
        val viewModel = SettingsViewModel(engine, settings)
        observe(viewModel)

        viewModel.onUpdateEngine()
        viewModel.onUpdateEngine()
        advanceUntilIdle()

        assertEquals(1, engine.updateCount)

        gate.complete(Unit)
        advanceUntilIdle()
    }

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
