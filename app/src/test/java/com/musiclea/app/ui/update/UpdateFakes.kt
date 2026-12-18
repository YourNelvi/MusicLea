package com.musiclea.app.ui.update

import com.musiclea.app.domain.update.ApkDownloadResult
import com.musiclea.app.domain.update.ApkDownloader
import com.musiclea.app.domain.update.ApkInstallResult
import com.musiclea.app.domain.update.ApkInstaller
import com.musiclea.app.domain.update.AppUpdateChecker
import com.musiclea.app.domain.update.AvailableUpdate
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.domain.update.UpdateCheckResult
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/** The update service, held in memory instead of on the network. */
class FakeAppUpdateChecker(
    override val currentVersion: String = "1.0.0",
    initialInterval: UpdateCheckInterval = UpdateCheckInterval.DAILY,
    initiallyEnabled: Boolean = true,
) : AppUpdateChecker {

    override var interval: UpdateCheckInterval = initialInterval
        private set

    var updatesEnabled: Boolean = initiallyEnabled
        private set

    override val enabled: Boolean
        get() = updatesEnabled

    var result: UpdateCheckResult = UpdateCheckResult.UpToDate
    var checkCount = 0
    var lastForce: Boolean? = null
    val dismissed = mutableListOf<String>()

    /** When set, the check waits on it before answering, the way the network does. */
    var checkGate: CompletableDeferred<Unit>? = null

    override val dismissedVersion: String?
        get() = dismissed.lastOrNull()

    override fun setInterval(interval: UpdateCheckInterval) {
        this.interval = interval
    }

    override fun setEnabled(enabled: Boolean) {
        updatesEnabled = enabled
    }

    override suspend fun check(force: Boolean): UpdateCheckResult {
        checkCount++
        lastForce = force
        checkGate?.await()
        return result
    }

    override fun dismiss(version: String) {
        dismissed += version
    }
}

/** The APK download, held in memory instead of on the network. */
class FakeApkDownloader(
    var result: ApkDownloadResult = ApkDownloadResult.Failure("The download was not set up"),
) : ApkDownloader {

    var downloadCount = 0

    /** When set, the download waits on it before answering, the way the network does. */
    var downloadGate: CompletableDeferred<Unit>? = null

    override suspend fun download(
        update: AvailableUpdate,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): ApkDownloadResult {
        downloadCount++
        onProgress(50L, 100L)
        downloadGate?.await()
        return result
    }
}

/** The system installer, held in memory instead of on the device. */
class FakeApkInstaller(
    var result: ApkInstallResult = ApkInstallResult.Started,
) : ApkInstaller {

    var installedFile: File? = null
    var installCount = 0
    var permissionSettingsOpened = 0

    override fun canInstall(): Boolean = true

    override fun install(apk: File): ApkInstallResult {
        installCount++
        installedFile = apk
        return result
    }

    override fun openPermissionSettings(): Boolean {
        permissionSettingsOpened++
        return true
    }
}
