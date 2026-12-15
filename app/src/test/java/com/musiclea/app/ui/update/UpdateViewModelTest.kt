package com.musiclea.app.ui.update

import com.musiclea.app.domain.update.ApkDownloadResult
import com.musiclea.app.domain.update.ApkInstallResult
import com.musiclea.app.domain.update.AvailableUpdate
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.domain.update.UpdateCheckResult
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
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    private val checker = FakeAppUpdateChecker()
    private val downloader = FakeApkDownloader()
    private val installer = FakeApkInstaller()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the launch check offers a newer release`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()

        assertEquals("1.1.0", states.last().available?.versionName)
        assertEquals("1.0.0", states.last().installedVersion)
        assertEquals(1, checker.checkCount)
        assertEquals("the launch check is never forced", false, checker.lastForce)
    }

    @Test
    fun `a release the user sent away is not offered again on its own`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        viewModel.onDismiss()
        advanceUntilIdle()

        assertNull(states.last().available)
        assertEquals(listOf("1.1.0"), checker.dismissed)
    }

    @Test
    fun `a manual check shows a release that was sent away`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.dismissed += "1.1.0"
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        assertNull("the launch check keeps quiet", states.last().available)

        viewModel.check(force = true)
        advanceUntilIdle()

        assertEquals("1.1.0", states.last().available?.versionName)
    }

    @Test
    fun `a download hands the verified file to the installer`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val apk = Files.createTempFile("musiclea-update", ".apk").toFile()
        try {
            checker.result = UpdateCheckResult.Available(release("1.1.0"))
            downloader.result = ApkDownloadResult.Success(apk)
            val viewModel = UpdateViewModel(checker, downloader, installer)
            val states = observe(viewModel)

            advanceUntilIdle()
            viewModel.onDownload()
            advanceUntilIdle()

            assertEquals(apk, installer.installedFile)
            assertEquals(1, downloader.downloadCount)
            assertNull("the notice is done", states.last().available)
        } finally {
            apk.delete()
        }
    }

    @Test
    fun `a download that fails shows the reason and installs nothing`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        downloader.result = ApkDownloadResult.Failure("No connection")
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        viewModel.onDownload()
        advanceUntilIdle()

        val state = states.last().downloadState
        assertTrue(state is UpdateDownloadState.Failed)
        assertEquals("No connection", (state as UpdateDownloadState.Failed).message)
        assertEquals(0, installer.installCount)
    }

    @Test
    fun `an installer that needs the permission asks for it`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val apk = Files.createTempFile("musiclea-update", ".apk").toFile()
        try {
            checker.result = UpdateCheckResult.Available(release("1.1.0"))
            downloader.result = ApkDownloadResult.Success(apk)
            installer.result = ApkInstallResult.NeedsPermission
            val viewModel = UpdateViewModel(checker, downloader, installer)
            val states = observe(viewModel)

            advanceUntilIdle()
            viewModel.onDownload()
            advanceUntilIdle()

            assertTrue(states.last().needsInstallPermission)
            assertTrue("the notice stays open", states.last().available != null)
        } finally {
            apk.delete()
        }
    }

    @Test
    fun `the permission switch is opened and the install is tried again`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val apk = Files.createTempFile("musiclea-update", ".apk").toFile()
        try {
            checker.result = UpdateCheckResult.Available(release("1.1.0"))
            downloader.result = ApkDownloadResult.Success(apk)
            installer.result = ApkInstallResult.NeedsPermission
            val viewModel = UpdateViewModel(checker, downloader, installer)
            val states = observe(viewModel)

            advanceUntilIdle()
            viewModel.onDownload()
            advanceUntilIdle()

            viewModel.onOpenInstallPermissionSettings()
            installer.result = ApkInstallResult.Started
            viewModel.onRetryInstall()
            advanceUntilIdle()

            assertEquals(1, installer.permissionSettingsOpened)
            assertEquals(2, installer.installCount)
            assertFalse(states.last().needsInstallPermission)
        } finally {
            apk.delete()
        }
    }

    @Test
    fun `the check interval is stored and shown`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        viewModel.onIntervalChange(UpdateCheckInterval.WEEKLY)
        advanceUntilIdle()

        assertEquals(UpdateCheckInterval.WEEKLY, checker.interval)
        assertEquals(UpdateCheckInterval.WEEKLY, states.last().interval)
    }

    @Test
    fun `a disabled update check does not reach the network`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.setEnabled(false)
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        viewModel.check(force = true)
        advanceUntilIdle()

        assertEquals("nothing was asked", 0, checker.checkCount)
        assertFalse(states.last().enabled)
        assertNull("no notice", states.last().available)
    }

    @Test
    fun `turning the update check on looks for a release right away`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.setEnabled(false)
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        viewModel.onEnabledChange(true)
        advanceUntilIdle()

        assertTrue(checker.enabled)
        assertTrue(states.last().enabled)
        assertEquals(1, checker.checkCount)
        assertEquals("1.1.0", states.last().available?.versionName)
    }

    @Test
    fun `turning the update check off hides the notice and remembers nothing`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        assertTrue("the notice is open", states.last().available != null)

        viewModel.onEnabledChange(false)
        advanceUntilIdle()

        assertFalse(checker.enabled)
        assertFalse(states.last().enabled)
        assertNull("the notice is gone", states.last().available)
        assertTrue("turning it off is not a dismissal", checker.dismissed.isEmpty())
    }

    @Test
    fun `turning the update check off cancels a check in flight`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Available(release("1.1.0"))
        checker.checkGate = CompletableDeferred()
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()
        viewModel.onEnabledChange(false)
        checker.checkGate?.complete(Unit)
        advanceUntilIdle()

        assertNull("the late answer is not news", states.last().available)
        assertFalse("the check is over", states.last().checking)
    }

    @Test
    fun `sending the notice away cancels a download in flight`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val apk = Files.createTempFile("musiclea-update", ".apk").toFile()
        try {
            checker.result = UpdateCheckResult.Available(release("1.1.0"))
            downloader.result = ApkDownloadResult.Success(apk)
            downloader.downloadGate = CompletableDeferred()
            val viewModel = UpdateViewModel(checker, downloader, installer)
            val states = observe(viewModel)

            advanceUntilIdle()
            viewModel.onDownload()
            advanceUntilIdle()
            viewModel.onDismiss()
            downloader.downloadGate?.complete(Unit)
            advanceUntilIdle()

            assertEquals("nothing is installed behind the user's back", 0, installer.installCount)
            assertNull(states.last().available)
        } finally {
            apk.delete()
        }
    }

    @Test
    fun `a check that fails says why`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        checker.result = UpdateCheckResult.Failed("No connection")
        val viewModel = UpdateViewModel(checker, downloader, installer)
        val states = observe(viewModel)

        advanceUntilIdle()

        assertEquals("No connection", states.last().message)
        assertNull(states.last().available)
    }

    /**
     * Watches the state of the screen while the action runs.
     *
     * The state only flows while something is watching it, so reading the value once is not
     * enough to see what the action did.
     */
    private fun TestScope.observe(viewModel: UpdateViewModel): List<UpdateUiState> {
        val states = mutableListOf<UpdateUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states.add(it) }
        }
        return states
    }

    /** A published release, newer than the installed build. */
    private fun release(version: String) = AvailableUpdate(
        versionName = version,
        releaseNotes = "What changed",
        releaseUrl = "https://github.com/YourNelvi/MusicLea/releases/latest",
        apkSizeBytes = 40_000_000L,
        apkUrl = "https://github.com/YourNelvi/MusicLea/releases/download/v$version/app.apk",
        apkDigest = "sha256:" + "a".repeat(64),
        apkName = "MusicLea-$version.apk",
    )
}
