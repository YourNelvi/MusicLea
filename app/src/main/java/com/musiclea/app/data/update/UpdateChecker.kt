package com.musiclea.app.data.update

import android.content.Context
import com.musiclea.app.domain.update.AppUpdateChecker
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.domain.update.UpdateCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub what the newest published release is.
 *
 * The check is made in two steps, because the two questions cost very different amounts. The
 * releases page answers "which version is published?" with a redirect, and the web front end does
 * not spend the API quota that every reader behind the same carrier shares. Only when that
 * redirect names a version newer than the installed one is the API asked for the notes, the APK
 * and the digest.
 *
 * The successful-check timestamp is persisted, so an app launch checks at most once per the
 * interval chosen in Settings. A manual check passes `force = true` and skips that throttle.
 */
class UpdateChecker(
    context: Context,
    private val preferences: UpdatePreferences = UpdatePreferences(context),
    override val currentVersion: String = installedVersion(context),
    private val clock: () -> Long = System::currentTimeMillis,
) : AppUpdateChecker {

    override val interval: UpdateCheckInterval
        get() = preferences.interval

    override val dismissedVersion: String?
        get() = preferences.dismissedVersion

    override val enabled: Boolean
        get() = preferences.enabled

    override fun setInterval(interval: UpdateCheckInterval) {
        preferences.interval = interval
    }

    override fun setEnabled(enabled: Boolean) {
        preferences.enabled = enabled
    }

    override fun dismiss(version: String) {
        preferences.dismissedVersion = version
    }

    override suspend fun check(force: Boolean): UpdateCheckResult {
        val now = clock()
        val due = shouldCheckForUpdate(
            enabled = enabled,
            lastCheckEpochMs = preferences.lastSuccessfulCheckEpochMs,
            nowEpochMs = now,
            force = force,
            interval = preferences.interval,
        )
        if (!due) {
            return UpdateCheckResult.Skipped
        }

        return try {
            val publishedVersion = fetchLatestPublishedVersion()
            if (publishedVersion.isEmpty()) {
                // Nothing is published yet: there is nothing to compare, and no reason to spend an
                // API call to learn the same thing.
                return UpdateCheckResult.UpToDate
            }
            if (!isNewerVersion(publishedVersion, currentVersion)) {
                preferences.lastSuccessfulCheckEpochMs = now
                return UpdateCheckResult.UpToDate
            }

            // Something newer exists, so now one API call buys the notes, the APK and the digest.
            // It is spent only when there is news.
            val release = parseLatestRelease(fetchLatestReleaseJson())
                ?: return UpdateCheckResult.Failed("No se pudo leer la respuesta de GitHub.")

            // Only a successful, parsed response is recorded. A network failure should not make
            // the app wait a whole interval before trying again.
            preferences.lastSuccessfulCheckEpochMs = now

            if (isNewerVersion(release.versionName, currentVersion)) {
                UpdateCheckResult.Available(release.toAvailableUpdate())
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (error: CancellationException) {
            // Cancelling the check is not a failure to report: the caller asked for it.
            throw error
        } catch (error: UpdateHttpException) {
            UpdateCheckResult.Failed(error.message ?: "No se pudo consultar la actualización.")
        } catch (error: IOException) {
            UpdateCheckResult.Failed("Sin conexión. Revisa tu red e inténtalo de nuevo.")
        } catch (error: Exception) {
            UpdateCheckResult.Failed("No se pudo consultar la actualización.")
        }
    }

    /**
     * Reads the version of the newest published release without spending API quota.
     *
     * The releases page answers with a redirect to the newest release, and the web front end is
     * not the API: its quota is orders of magnitude bigger and it is not shared per carrier the
     * way the API's sixty requests per hour are.
     */
    private suspend fun fetchLatestPublishedVersion(): String = withContext(Dispatchers.IO) {
        val connection = openConnection(GITHUB_RELEASES_LATEST_PAGE)
        try {
            connection.setRequestProperty("User-Agent", "SoundReel/$currentVersion")
            // The redirect IS the answer: following it would download the whole release page to
            // read one word.
            connection.instanceFollowRedirects = false

            when (val code = connection.responseCode) {
                404 -> throw UpdateHttpException("Aún no hay versiones publicadas.")

                403, 429 ->
                    throw UpdateHttpException("GitHub está limitando las peticiones. Inténtalo más tarde.")

                in 300..399 -> versionFromReleaseRedirect(connection.getHeaderField("Location"))

                in 200..299 -> ""

                else -> throw UpdateHttpException("GitHub respondió HTTP $code.")
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Reads the release itself, the one call that spends API quota. */
    private suspend fun fetchLatestReleaseJson(): String = withContext(Dispatchers.IO) {
        val connection = openConnection(GITHUB_RELEASES_LATEST_URL)
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "SoundReel/$currentVersion")

            when (val code = connection.responseCode) {
                in 200..299 -> connection.inputStream.bufferedReader().use { it.readText() }

                403, 429 ->
                    throw UpdateHttpException("GitHub está limitando las peticiones. Inténtalo más tarde.")

                404 -> throw UpdateHttpException("Aún no hay versiones publicadas.")

                else -> throw UpdateHttpException("GitHub respondió HTTP $code.")
            }
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * A launch check is due when the chosen interval has elapsed, when none has succeeded yet, or
 * when the clock moved backwards. A manual check always runs, and "manual" forbids every automatic
 * one.
 */
internal fun shouldCheckForUpdate(
    enabled: Boolean,
    lastCheckEpochMs: Long,
    nowEpochMs: Long,
    force: Boolean,
    interval: UpdateCheckInterval,
): Boolean {
    // A disabled app asks nothing: not on launch, not by hand.
    if (!enabled) return false
    if (force) return true
    val intervalMs = interval.intervalMs ?: return false
    if (lastCheckEpochMs <= 0L) return true
    if (nowEpochMs < lastCheckEpochMs) return true
    return nowEpochMs - lastCheckEpochMs >= intervalMs
}

/** The version the device is running, read from the installed package. */
internal fun installedVersion(context: Context): String {
    @Suppress("DEPRECATION")
    return runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()
}

private fun openConnection(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        requestMethod = "GET"
    }

/** A failure with a message the user can act on, as opposed to a broken connection. */
private class UpdateHttpException(message: String) : IOException(message)

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000
