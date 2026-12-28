package com.musiclea.app.data.download

import com.musiclea.app.domain.engine.OutputType
import java.io.File
import java.security.MessageDigest

/**
 * The name of the working folder a link downloads into.
 *
 * The folder is named after the link and the medium, not after the attempt: an attempt that is
 * retried, or picked up again after the app was closed, gets a new id every time, and a folder
 * named after the id would never see the half-written file its predecessor left behind.
 */
internal fun stagingKey(url: String, outputType: OutputType): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("${outputType.name}|${url.trim()}".toByteArray(Charsets.UTF_8))
    return digest.take(KEY_BYTES).joinToString("") { "%02x".format(it) }
}

/**
 * Whether a file in a working folder is a piece the engine can carry on from.
 *
 * Partial downloads (`.part`), the engine's bookkeeping (`.ytdl`) and the streams it already
 * finished and has not merged yet (`.f251.webm`) are worth keeping. Everything else is the product
 * of a step that may have been cut short, and is rebuilt.
 */
internal fun isResumableFragment(name: String): Boolean =
    name.endsWith(".part") ||
        name.contains(".part-Frag") ||
        name.endsWith(".ytdl") ||
        FORMAT_FRAGMENT.containsMatchIn(name) && !name.contains(".temp.")

/**
 * Leaves in [directory] only what a resumed download can use.
 *
 * A half-finished conversion or a stale cover would otherwise be picked up as the finished file.
 */
internal fun prepareStaging(directory: File) {
    directory.listFiles()?.forEach { file ->
        if (file.isFile && !isResumableFragment(file.name)) file.delete()
        if (file.isDirectory) file.deleteRecursively()
    }
}

/**
 * Whether a working folder was forgotten.
 *
 * It is forgotten when nothing in it was touched for [maxAgeMs] and it holds nothing but pieces of
 * a download: a finished file in there may be one the collection refused, and that is never
 * thrown away on a guess.
 */
internal fun isAbandonedStaging(
    directory: File,
    now: Long,
    maxAgeMs: Long = STAGING_MAX_AGE_MS,
): Boolean {
    val files = directory.walkTopDown().filter { it.isFile }.toList()
    val newest = (files.maxOfOrNull { it.lastModified() } ?: directory.lastModified())
    if (now - newest < maxAgeMs) return false
    return files.all { isResumableFragment(it.name) }
}

internal const val STAGING_MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000

private const val KEY_BYTES = 8
private val FORMAT_FRAGMENT = Regex("""\.f[0-9]+(\.[A-Za-z0-9]+)*$""")
