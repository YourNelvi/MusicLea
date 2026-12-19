package com.musiclea.app.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.data.update.shouldShowUpdate
import com.musiclea.app.domain.update.ApkDownloadResult
import com.musiclea.app.domain.update.ApkDownloader
import com.musiclea.app.domain.update.ApkInstallResult
import com.musiclea.app.domain.update.ApkInstaller
import com.musiclea.app.domain.update.AppUpdateChecker
import com.musiclea.app.domain.update.AvailableUpdate
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.domain.update.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** What the notice is doing with the APK right now. */
sealed interface UpdateDownloadState {

    /** Nothing is being downloaded. */
    data object Idle : UpdateDownloadState

    /** The APK is coming down. */
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : UpdateDownloadState

    /** The APK was downloaded and verified, and is waiting for the installer. */
    data class Ready(val file: File) : UpdateDownloadState

    /** The download failed. */
    data class Failed(val message: String) : UpdateDownloadState
}

/** Everything the notice and the settings row need to know. */
data class UpdateUiState(
    val available: AvailableUpdate? = null,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val installedVersion: String = "",
    val interval: UpdateCheckInterval = UpdateCheckInterval.DAILY,
    val enabled: Boolean = false,
    val checking: Boolean = false,
    val message: String? = null,
    val needsInstallPermission: Boolean = false,
)

/** The five facts the state is made of, joined before the last one is added. */
private data class CoreUpdateState(
    val available: AvailableUpdate?,
    val downloadState: UpdateDownloadState,
    val interval: UpdateCheckInterval,
    val checking: Boolean,
    val message: String?,
)

/**
 * Owns the update notice.
 *
 * The check runs when the app opens, and the interval chosen in Settings decides how often that
 * is allowed to reach the network. A manual check from Settings always runs, because the user
 * asked for it.
 */
class UpdateViewModel(
    private val checker: AppUpdateChecker,
    private val downloader: ApkDownloader,
    private val installer: ApkInstaller,
) : ViewModel() {

    private val available = MutableStateFlow<AvailableUpdate?>(null)
    private val downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    private val interval = MutableStateFlow(checker.interval)
    private val enabled = MutableStateFlow(checker.enabled)
    private val checking = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val needsInstallPermission = MutableStateFlow(false)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private val coreState: Flow<CoreUpdateState> =
        combine(available, downloadState, interval, checking, message) {
                update, download, interval, checking, message ->
            CoreUpdateState(update, download, interval, checking, message)
        }

    val uiState: StateFlow<UpdateUiState> =
        combine(coreState, needsInstallPermission, enabled) { core, needsPermission, isEnabled ->
            UpdateUiState(
                available = core.available,
                downloadState = core.downloadState,
                installedVersion = checker.currentVersion,
                interval = core.interval,
                enabled = isEnabled,
                checking = core.checking,
                message = core.message,
                needsInstallPermission = needsPermission,
            )
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
                initialValue = UpdateUiState(
                    installedVersion = checker.currentVersion,
                    interval = checker.interval,
                    enabled = checker.enabled,
                ),
            )

    init {
        // The app opens, so this is the moment the check belongs to. The interval decides whether
        // this launch is allowed to ask.
        check(force = false)
    }

    /**
     * Asks GitHub what the newest release is.
     *
     * @param force runs the check even when the interval has not elapsed yet.
     */
    fun check(force: Boolean) {
        // A disabled app asks nothing: the switch in Settings is the first word.
        if (!enabled.value) return
        // The flag is raised before the coroutine starts, so a second tap while the check is
        // still queued cannot start a second one.
        if (checking.value) return
        checking.value = true
        message.value = null

        val job = viewModelScope.launch {
            when (val result = checker.check(force)) {
                is UpdateCheckResult.Available -> {
                    // The switch may have gone off while the question was in flight: a late
                    // answer is not news.
                    if (!enabled.value) return@launch
                    val shown = shouldShowUpdate(
                        releaseVersion = result.update.versionName,
                        currentVersion = checker.currentVersion,
                        dismissedVersion = checker.dismissedVersion,
                        manual = force,
                    )
                    if (shown) {
                        available.value = result.update
                    } else {
                        // The user already sent this version away. It is not news, and a notice
                        // they declined is not repeated on every launch.
                        message.value = null
                    }
                }

                UpdateCheckResult.UpToDate -> message.value = "SoundReel está actualizado"

                UpdateCheckResult.Skipped -> message.value = null

                is UpdateCheckResult.Failed -> message.value = result.message
            }
        }
        checkJob = job
        // A cancelled check never reaches the end of the body above: this is what clears the
        // flag in that case, unless a newer check already owns it.
        job.invokeOnCompletion { if (checkJob === job) checking.value = false }
    }

    /** Changes how often the app checks on its own. */
    fun onIntervalChange(interval: UpdateCheckInterval) {
        checker.setInterval(interval)
        this.interval.value = interval
    }

    /**
     * Turns the update check on or off.
     *
     * Turning it on looks for a release right away: the user just asked for it. Turning it off
     * takes the notice away without recording a dismissal, because the user did not send the
     * release away - they turned the whole thing off.
     */
    fun onEnabledChange(enabled: Boolean) {
        checker.setEnabled(enabled)
        this.enabled.value = enabled
        if (enabled) {
            check(force = true)
        } else {
            // A check already in flight is cancelled: its answer arrives after the switch went
            // off, and the switch is the first word.
            checkJob?.cancel()
            checkJob = null
            checking.value = false
            stopDownload()
            available.value = null
            needsInstallPermission.value = false
            message.value = null
        }
    }

    /** Downloads the published APK and, once it is proved, opens the installer. */
    fun onDownload() {
        val update = available.value ?: return
        if (downloadJob?.isActive == true) return

        downloadState.value = UpdateDownloadState.Downloading(0L, 0L)
        downloadJob = viewModelScope.launch {
            val result = downloader.download(update) { bytesRead, totalBytes ->
                downloadState.value = UpdateDownloadState.Downloading(bytesRead, totalBytes)
            }
            when (result) {
                is ApkDownloadResult.Success -> {
                    // The notice may be gone by the time the bytes arrive: nothing is installed
                    // behind the user's back.
                    if (available.value?.versionName != update.versionName) {
                        result.file.delete()
                        return@launch
                    }
                    downloadState.value = UpdateDownloadState.Ready(result.file)
                    installDownloadedUpdate()
                }

                is ApkDownloadResult.Failure -> {
                    downloadState.value = UpdateDownloadState.Failed(result.message)
                }
            }
        }
    }

    /** Stops a download that is on its way. */
    fun onCancelDownload() {
        stopDownload()
    }

    /** Sends the notice away, remembering the version so it is not repeated. */
    fun onDismiss() {
        available.value?.let { update -> checker.dismiss(update.versionName) }
        available.value = null
        stopDownload()
        needsInstallPermission.value = false
    }

    /** Cancels the download in flight and removes whatever it already wrote. */
    private fun stopDownload() {
        downloadJob?.cancel()
        downloadJob = null
        (downloadState.value as? UpdateDownloadState.Ready)?.file?.delete()
        downloadState.value = UpdateDownloadState.Idle
    }

    /** Opens the switch where Android lets an app install packages. */
    fun onOpenInstallPermissionSettings() {
        installer.openPermissionSettings()
    }

    /** Tries the installer again, after the user says the switch is on. */
    fun onRetryInstall() {
        installDownloadedUpdate()
    }

    /** Closes the permission request without installing anything. */
    fun onDismissInstallPermission() {
        needsInstallPermission.value = false
    }

    /**
     * Hands the verified APK to Android.
     *
     * Android refuses to install a package the app was not allowed to install, and the grant
     * lives in a settings screen the app cannot open for itself. When the grant is missing, the
     * notice says so instead of failing silently after the download already happened.
     */
    private fun installDownloadedUpdate() {
        val ready = downloadState.value as? UpdateDownloadState.Ready ?: return
        when (val result = installer.install(ready.file)) {
            ApkInstallResult.Started -> {
                // The system installer took over. The notice has done its job, and the file stays
                // in place until Android reads it.
                available.value = null
                downloadState.value = UpdateDownloadState.Idle
                needsInstallPermission.value = false
            }

            ApkInstallResult.NeedsPermission -> {
                needsInstallPermission.value = true
            }

            is ApkInstallResult.Failed -> {
                downloadState.value = UpdateDownloadState.Failed(result.message)
            }
        }
    }
}
