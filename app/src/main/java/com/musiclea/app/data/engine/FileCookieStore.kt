package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Keeps the imported cookies in a directory the app owns.
 *
 * The engine reads the file straight from disk, so the format is the one yt-dlp expects: a
 * Netscape cookie jar, one cookie per line and seven tab separated fields. The directory is
 * taken as a parameter instead of being read from a `Context`, so the whole behaviour can be
 * exercised without a device.
 */
class FileCookieStore(
    private val directory: File,
) : CookieStore {

    private val target = File(directory, COOKIE_FILE_NAME)

    // A jar holds around a hundred thousand bytes, and the settings screen asks for the count
    // every time it is shown, so it is read once instead of on every read.
    private var storedCount: Int = target.takeIf { it.isFile }?.let { countIn(it) } ?: 0

    override fun file(): File? = target.takeIf { storedCount > 0 && it.isFile }

    override fun count(): Int = storedCount

    override fun import(text: String?): CookieImport {
        if (text.isNullOrBlank()) return CookieImport.Empty
        val count = countIn(text)
        if (count == 0) return CookieImport.NotNetscape
        if (!directory.isDirectory && !directory.mkdirs()) {
            return CookieImport.Failed(STORAGE_FAILURE)
        }
        val temporary = File(directory, TEMPORARY_FILE_NAME)
        return try {
            temporary.writeText(text)
            // The replacement is one move over the old file, so a half written jar is never
            // where the engine could read it. `REPLACE_EXISTING` is what makes this a single
            // step: deleting the old jar first would leave the user with no credential at all
            // if the move then failed, which is exactly what a failed import must not do.
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
            storedCount = count
            CookieImport.Imported(count)
        } catch (error: Exception) {
            temporary.delete()
            CookieImport.Failed(STORAGE_FAILURE)
        }
    }

    override fun clear() {
        target.delete()
        storedCount = 0
    }
}

/** The directory name the app uses under its private files. */
internal const val COOKIE_DIRECTORY_NAME = "cookies"

private const val COOKIE_FILE_NAME = "cookies.txt"
private const val TEMPORARY_FILE_NAME = "cookies.txt.tmp"
private const val STORAGE_FAILURE = "The cookies could not be stored"

/** Netscape writes one cookie per line, in seven tab separated fields. */
private const val FIELDS = 7

/** The most a jar may hold before the picked file is treated as the wrong one. */
internal const val MAX_JAR_BYTES = 4 * 1024 * 1024

/** The marker a browser prepends to an http-only cookie, in front of the domain. */
private const val HTTP_ONLY_MARKER = "#HttpOnly_"

/** Every other line starting with this is a comment, including the jar's own header. */
private const val COMMENT_MARKER = "#"

/** Counts the cookies a jar holds, ignoring its comments and its blank lines. */
internal fun countIn(text: String): Int = text.lineSequence().count(::isCookieLine)

/** Counts a jar file's cookies, treating an unreadable file as an empty one. */
internal fun countIn(file: File): Int =
    runCatching { countIn(file.readText()) }.getOrDefault(0)

/**
 * Reads a picked file as a jar, refusing one larger than [MAX_JAR_BYTES].
 *
 * A browser export is a few hundred kilobytes. A truncated read would silently drop cookies, so
 * an oversized file is reported as unreadable instead of being stored half way.
 */
internal fun InputStream.readJarText(): String? {
    val collected = ByteArrayOutputStream()
    val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = read(chunk)
        if (read < 0) break
        collected.write(chunk, 0, read)
        if (collected.size() > MAX_JAR_BYTES) return null
    }
    return collected.toString(Charsets.UTF_8.name())
}

private fun isCookieLine(line: String): Boolean {
    if (line.isBlank()) return false
    val fields = line.removePrefix(HTTP_ONLY_MARKER)
    if (fields.startsWith(COMMENT_MARKER)) return false
    return fields.split('\t').size == FIELDS
}
