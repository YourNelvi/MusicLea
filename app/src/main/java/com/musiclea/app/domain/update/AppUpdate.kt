package com.musiclea.app.domain.update

import java.io.File

/**
 * A published release that is newer than the build installed on the device.
 *
 * @property versionName the version the release publishes, without the tag prefix.
 * @property releaseNotes what the release says changed.
 * @property releaseUrl the page a person can read when the APK cannot be installed from here.
 * @property apkSizeBytes how big the published APK is, when the release says.
 * @property apkUrl where the APK is published.
 * @property apkDigest the published SHA-256 of the APK, already normalized to its hex payload.
 * @property apkName the file name the release published the APK under.
 */
data class AvailableUpdate(
    val versionName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkSizeBytes: Long?,
    val apkUrl: String?,
    val apkDigest: String?,
    val apkName: String?,
) {
    /**
     * Whether the APK can be downloaded and proved.
     *
     * Without a published digest there is no way to tell the downloaded bytes from any other
     * file, so the app offers the release page instead of an install it cannot verify.
     */
    val downloadable: Boolean
        get() = !apkUrl.isNullOrBlank() && !apkDigest.isNullOrBlank()
}

/** The outcome of one update check. */
sealed interface UpdateCheckResult {

    /** A newer release is published. */
    data class Available(val update: AvailableUpdate) : UpdateCheckResult

    /** The installed build is already the newest one. */
    data object UpToDate : UpdateCheckResult

    /** The check was not due yet, so nothing was asked. */
    data object Skipped : UpdateCheckResult

    /** The check could not be made, and the reason why. */
    data class Failed(val message: String) : UpdateCheckResult
}

/**
 * How often the app may ask GitHub for a new release on its own.
 *
 * The interval never gates the manual check: a check the user asks for always runs.
 */
enum class UpdateCheckInterval(val storageKey: String) {

    /** Once a day, when the app opens. */
    DAILY("daily"),

    /** Once a week, when the app opens. */
    WEEKLY("weekly"),

    /** Only when the user asks for it. */
    MANUAL("manual");

    /** Milliseconds between automatic checks, or null when the app never checks on its own. */
    val intervalMs: Long?
        get() = when (this) {
            DAILY -> 24L * 60L * 60L * 1000L
            WEEKLY -> 7L * 24L * 60L * 60L * 1000L
            MANUAL -> null
        }

    /** The value shown at the end of the settings row. */
    val label: String
        get() = when (this) {
            DAILY -> "Daily"
            WEEKLY -> "Weekly"
            MANUAL -> "Manual"
        }

    companion object {
        /**
         * Turns a stored value back into an interval.
         *
         * A missing or unknown value means the default, never "manual": an unreadable preference
         * must not silently turn update checks off.
         */
        fun fromStorage(value: String?): UpdateCheckInterval =
            entries.firstOrNull { it.storageKey == value } ?: DAILY
    }
}

/** The app's own port for the update service. */
interface AppUpdateChecker {

    /** The interval in force right now. */
    val interval: UpdateCheckInterval

    /**
     * Whether the app is allowed to check for a new release at all.
     *
     * It is off until the user turns it on: the check reads a public GitHub repository, and a
     * private one cannot be read without a token.
     */
    val enabled: Boolean

    /** The version the device is running, which every published version is compared against. */
    val currentVersion: String

    /** The release the user sent away with "Later", when there is one. */
    val dismissedVersion: String?

    /** Changes how often the app checks on its own. */
    fun setInterval(interval: UpdateCheckInterval)

    /** Turns the update check on or off. */
    fun setEnabled(enabled: Boolean)

    /**
     * Asks GitHub what the newest published release is.
     *
     * @param force runs the check even when the interval has not elapsed yet.
     */
    suspend fun check(force: Boolean = false): UpdateCheckResult

    /** Remembers that the user sent this version away. */
    fun dismiss(version: String)
}

/** The outcome of downloading the published APK. */
sealed interface ApkDownloadResult {

    /** The APK was downloaded and its bytes match the published digest. */
    data class Success(val file: File) : ApkDownloadResult

    /** The download failed, and the reason why. */
    data class Failure(val message: String) : ApkDownloadResult
}

/** Downloads the published APK and proves it is the published one. */
interface ApkDownloader {

    /**
     * Downloads the APK of [update] into the app's own storage.
     *
     * @param onProgress reports how many bytes were read and how many the server promised.
     */
    suspend fun download(
        update: AvailableUpdate,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): ApkDownloadResult
}

/** What the installer did with a downloaded APK. */
sealed interface ApkInstallResult {

    /** The system installer was opened. */
    data object Started : ApkInstallResult

    /** The user has not allowed this app to install packages yet. */
    data object NeedsPermission : ApkInstallResult

    /** The installer could not be opened. */
    data class Failed(val message: String) : ApkInstallResult
}

/** Hands a verified APK to Android's package installer. */
interface ApkInstaller {

    /** Whether the user already allowed this app to install packages. */
    fun canInstall(): Boolean

    /** Opens the system installer for the downloaded APK. */
    fun install(apk: File): ApkInstallResult

    /** Opens the "install unknown apps" switch of this app. */
    fun openPermissionSettings(): Boolean
}
