package com.musiclea.app.data.update

import android.content.Context
import com.musiclea.app.domain.update.ApkDownloadResult
import com.musiclea.app.domain.update.AvailableUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/** Directory under `filesDir` that holds the downloaded, verified APK. */
internal const val UPDATE_DIR = "updates"

/** How many bytes may pass between two progress reports. */
private const val PROGRESS_STEP_BYTES = 256L * 1024L

private const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
private const val HEX_DIGITS = "0123456789abcdef"
private const val SHA256_PREFIX = "sha256:"

/**
 * Downloads the published APK and proves it is the published artifact before anyone gets a chance
 * to run it.
 *
 * The SHA-256 is computed from the same bytes that are written to disk, in one pass: re-reading a
 * 40 MB file just to hash it would double the work and leave a window where the hash and the file
 * could disagree. A mismatch deletes the file instead of returning it, so no install path ever
 * sees unverified bytes.
 */
class PublishedApkDownloader(
    private val directory: File,
) : com.musiclea.app.domain.update.ApkDownloader {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, UPDATE_DIR))

    /** Removes leftovers: a stale APK is tens of megabytes nobody asked to keep. */
    fun clearPending() {
        directory.listFiles()?.forEach { it.delete() }
    }

    @OptIn(InternalCoroutinesApi::class)
    override suspend fun download(
        update: AvailableUpdate,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        val url = update.apkUrl
        val expectedSha256 = update.apkDigest
        if (url.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
            return@withContext ApkDownloadResult.Failure(
                "The release does not publish an APK this app can verify.",
            )
        }

        directory.mkdirs()
        // A previous attempt left either a partial file or an older release. Neither one should
        // be installable.
        clearPending()

        // A unique partial name: a cancelled attempt deletes by path in its `finally`, and it
        // must never delete the file a newer attempt is writing under the same name.
        val fileName = updateApkFileName(update.versionName)
        val partial = File(directory, "$fileName.${UUID.randomUUID()}.part")
        val target = File(directory, fileName)
        val connection = openConnection(url)

        // Cancel the socket the moment cancellation starts, not when the body finally returns.
        // Without this, a blocked read keeps the download alive until the read timeout, and
        // "Cancel" looks broken for that long.
        currentCoroutineContext()[Job]?.invokeOnCompletion(
            onCancelling = true,
            invokeImmediately = true,
        ) { connection.disconnect() }

        try {
            currentCoroutineContext().ensureActive()
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext ApkDownloadResult.Failure("The download failed (HTTP $code).")
            }

            val totalBytes = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesRead = 0L
            var reportedAt = 0L

            connection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break

                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        bytesRead += count

                        val stepReached = bytesRead - reportedAt >= PROGRESS_STEP_BYTES
                        val downloadFinished = totalBytes > 0L && bytesRead >= totalBytes
                        if (stepReached || downloadFinished) {
                            reportedAt = bytesRead
                            onProgress(bytesRead, totalBytes)
                        }
                    }
                }
            }

            val actualSha256 = digest.digest().toHexString()
            if (!actualSha256.equals(expectedSha256.trim(), ignoreCase = true)) {
                partial.delete()
                return@withContext ApkDownloadResult.Failure(
                    "The APK does not match the published SHA-256. It was discarded without " +
                        "installing it.",
                )
            }

            // `renameTo` is atomic inside the same directory, so a reader never observes a
            // half-written APK under the final name.
            target.delete()
            if (!partial.renameTo(target)) {
                partial.delete()
                return@withContext ApkDownloadResult.Failure(
                    "The downloaded APK could not be saved.",
                )
            }

            ApkDownloadResult.Success(target)
        } catch (error: IOException) {
            partial.delete()
            ApkDownloadResult.Failure("No connection. Check your network and try again.")
        } finally {
            connection.disconnect()
            if (!currentCoroutineContext().isActive) {
                // Cancelling the coroutine closes the socket; otherwise a blocked read would keep
                // the download alive after the notice is gone.
                partial.delete()
            }
        }
    }
}

/**
 * Reads the hex payload of a GitHub asset `digest` field.
 *
 * GitHub reports `sha256:<64 hex>`. Anything else — a different algorithm, a truncated hash, a
 * value that is not a digest at all — returns null, and a null digest is what disables the in-app
 * download.
 */
internal fun parseSha256Digest(digest: String?): String? {
    val value = digest?.trim().orEmpty()
    if (value.length <= SHA256_PREFIX.length) return null
    if (!value.startsWith(SHA256_PREFIX, ignoreCase = true)) return null

    val hex = value.substring(SHA256_PREFIX.length)
    if (hex.length != 64) return null
    if (!hex.all { it.isHexDigit() }) return null

    return hex.lowercase()
}

internal fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

/**
 * The file name an update is stored under.
 *
 * The version comes from a release tag, which is remote input: every character that is not safe
 * in a file name becomes an underscore, so a tag can never steer the download outside
 * `filesDir/updates/`.
 */
internal fun updateApkFileName(versionName: String): String {
    val safeVersion = versionName.trim()
        .map { character ->
            when {
                character in 'a'..'z' || character in 'A'..'Z' -> character
                character in '0'..'9' -> character
                character == '.' || character == '-' || character == '_' -> character
                else -> '_'
            }
        }
        .joinToString("")
        .trim('.', '-', '_')

    return "MusicLea-${safeVersion.ifEmpty { "update" }}.apk"
}

/**
 * Download progress as a whole percentage, or null when the total is unknown and the bar has to
 * stay indeterminate.
 */
internal fun downloadProgressPercent(bytesRead: Long, totalBytes: Long): Int? {
    if (totalBytes <= 0L || bytesRead < 0L) return null
    val fraction = bytesRead.toDouble() / totalBytes.toDouble()
    return (fraction.coerceIn(0.0, 1.0) * 100).toInt()
}

internal fun ByteArray.toHexString(): String = buildString(size * 2) {
    for (byte in this@toHexString) {
        val value = byte.toInt() and 0xFF
        append(HEX_DIGITS[value ushr 4])
        append(HEX_DIGITS[value and 0x0F])
    }
}

private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

private fun openConnection(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        requestMethod = "GET"
    }

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000
