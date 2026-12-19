package com.musiclea.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.musiclea.app.domain.update.ApkInstallResult
import java.io.File

/**
 * Hands a verified APK to Android's package installer.
 *
 * There is no silent path here: only a system app or a device owner can install without asking.
 * What this object can do is make the prerequisite explicit — without the per-app "install
 * unknown apps" grant, the installer activity refuses to open at all.
 */
class SystemApkInstaller(
    context: Context,
) : com.musiclea.app.domain.update.ApkInstaller {

    private val appContext = context.applicationContext

    override fun canInstall(): Boolean =
        appContext.packageManager.canRequestPackageInstalls()

    override fun install(apk: File): ApkInstallResult {
        if (!apk.isFile || apk.length() <= 0L) {
            return ApkInstallResult.Failed("El APK descargado ya no está disponible.")
        }

        if (!canInstall()) return ApkInstallResult.NeedsPermission

        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apk,
            )

            appContext.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, APK_MIME_TYPE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    // The installer is opened from the application context, so it needs its own
                    // task: the person who tapped the button may already be somewhere else.
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )

            ApkInstallResult.Started
        } catch (error: Exception) {
            ApkInstallResult.Failed("No se pudo abrir el instalador de Android.")
        }
    }

    /**
     * Sends the user straight to this app's "install unknown apps" switch, not to the generic
     * list of every app that asked for it.
     */
    override fun openPermissionSettings(): Boolean = runCatching {
        appContext.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(Uri.parse("package:${appContext.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    private companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
