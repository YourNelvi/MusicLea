package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.CookieStoreStatus
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Keeps the imported cookies in a directory the app owns, one subdirectory per service.
 *
 * The engine reads the file straight from disk, so the format is the one yt-dlp expects: a
 * Netscape cookie jar, one cookie per line and seven tab separated fields. The root is taken as
 * a parameter instead of being read from a `Context`, so the whole behaviour can be exercised
 * without a device.
 *
 * [root] holds `<directoryName>/cookies.txt` for each [CookieStoreId]. A jar left directly in
 * [root] by older versions is never read, served or touched: it is kept as it was until a
 * migration is validated, so old YouTube Music cookies cannot leak into another service.
 */
class FileCookieStore internal constructor(
    private val root: File,
    private val moveIntoPlace: (source: File, target: File) -> Unit,
) : CookieStore {

    constructor(root: File) : this(root, ::replaceJar)

    // A jar holds around a hundred thousand bytes, and the settings screen asks for the count
    // every time it is shown, so each service's count is read once instead of on every read.
    private val counts = mutableMapOf<CookieStoreId, Int>()

    @Synchronized
    override fun file(id: CookieStoreId): File? =
        fileFor(id).takeIf { it.isFile && count(id) > 0 }

    @Synchronized
    override fun count(id: CookieStoreId): Int =
        counts.getOrPut(id) {
            fileFor(id).takeIf { it.isFile }?.let(::countIn) ?: 0
        }

    @Synchronized
    override fun status(id: CookieStoreId): CookieStoreStatus {
        val file = fileFor(id)
        if (!file.isFile) {
            return CookieStoreStatus.absent(id)
        }
        // The jar is read once and told apart from the rest: the count comes from the same parse
        // that decides whether the format is good, so the two answers cannot disagree.
        val parsed = runCatching { parseJar(file.readText()) }.getOrDefault(JarParse.Invalid)
        return CookieStoreStatus(
            storeId = id,
            exists = true,
            importedAtEpochMillis = importTime(id, file),
            byteCount = file.length(),
            formatValid = parsed is JarParse.Valid,
            cookieCount = (parsed as? JarParse.Valid)?.cookieCount ?: 0,
        )
    }

    /**
     * When the jar was imported.
     *
     * The date the file carries is the date it was saved, not the date the user imported it, so
     * the moment of the import is written beside the jar when it lands. The jar itself is never
     * touched: it is the file the user picked and it stays exactly as it was. A jar that was
     * imported by an older version of the app has no such note, and the date of the file is the
     * closest thing known about it.
     */
    private fun importTime(id: CookieStoreId, file: File): Long =
        markerFor(id).takeIf { it.isFile }
            ?.let { runCatching { it.readText().trim().toLong() }.getOrNull() }
            ?: file.lastModified()

    /** Writes when the jar was imported, so the note survives the app being closed. */
    private fun recordImportTime(id: CookieStoreId) {
        runCatching { markerFor(id).writeText(System.currentTimeMillis().toString()) }
    }

    @Synchronized
    override fun import(id: CookieStoreId, text: String?): CookieImport {
        if (text.isNullOrBlank()) return CookieImport.Empty
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_JAR_BYTES) return CookieImport.Failed(JAR_TOO_LARGE)
        val parsed = parseJar(text)
        if (parsed !is JarParse.Valid) return CookieImport.NotNetscape
        val directory = directoryFor(id)
        if (!directory.isDirectory && !directory.mkdirs()) {
            return CookieImport.Failed(STORAGE_FAILURE)
        }
        val target = fileFor(id)
        val temporary = File(directory, TEMPORARY_FILE_NAME)
        return try {
            temporary.writeBytes(bytes)
            // The format is checked again on what landed in the directory, so a partial write
            // can never replace a good jar.
            if (parseJar(temporary.readText()) !is JarParse.Valid) {
                temporary.delete()
                return CookieImport.Failed(STORAGE_FAILURE)
            }
            moveIntoPlace(temporary, target)
            counts[id] = parsed.cookieCount
            recordImportTime(id)
            CookieImport.Imported(parsed.cookieCount)
        } catch (error: Exception) {
            temporary.delete()
            CookieImport.Failed(STORAGE_FAILURE)
        }
    }

    @Synchronized
    override fun clear(id: CookieStoreId): Boolean {
        val directory = directoryFor(id)
        val target = fileFor(id)
        val removed = !target.exists() || target.delete()
        if (!removed) {
            // The jar is still there, so the temporary file and the backup are still the only
            // copies of what the service had. They stay until the jar is really gone.
            return false
        }
        File(directory, TEMPORARY_FILE_NAME).delete()
        File(directory, BACKUP_FILE_NAME).delete()
        markerFor(id).delete()
        counts[id] = 0
        return true
    }

    private fun directoryFor(id: CookieStoreId): File = File(root, id.directoryName)

    private fun fileFor(id: CookieStoreId): File = File(directoryFor(id), COOKIE_FILE_NAME)

    private fun markerFor(id: CookieStoreId): File =
        File(directoryFor(id), IMPORT_MARKER_FILE_NAME)
}

/**
 * Replaces [target] with the already validated [source] in the same directory.
 *
 * The previous jar is kept as a private backup until the move succeeds; if the move fails after
 * the old jar disappeared, the backup is restored. Both the backup and the temporary file live
 * beside the target so a failure never crosses a filesystem boundary.
 *
 * The two moves are parameters so the failure path can be exercised without a broken filesystem:
 * the production behaviour stays the one below, and a test can make a move or a restore fail on
 * purpose. When the restore itself fails, the backup stays on disk (it is then the only copy of the
 * previous jar) and the failure travels with the error that caused it instead of being swallowed.
 */
internal fun replaceJar(
    source: File,
    target: File,
    move: (File, File) -> Unit = ::moveAtomically,
    restore: (File, File) -> Unit = ::moveReplacing,
) {
    val directory = target.parentFile
    val backup = File(directory, BACKUP_FILE_NAME)
    val hadPrevious = target.isFile
    var restoreFailed = false
    try {
        if (hadPrevious) {
            backup.delete()
            Files.copy(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        move(source, target)
    } catch (error: Exception) {
        if (!target.isFile && hadPrevious && backup.isFile) {
            try {
                restore(backup, target)
            } catch (restoreError: Exception) {
                error.addSuppressed(restoreError)
                restoreFailed = true
            }
        }
        throw error
    } finally {
        if (!restoreFailed) backup.delete()
    }
}

/** Moves [source] over [target], atomically when the filesystem allows it. */
private fun moveAtomically(source: File, target: File) {
    try {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/** Moves [source] over [target], replacing whatever is there. */
private fun moveReplacing(source: File, target: File) {
    Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
}

/** The directory name the app uses under its private files. */
internal const val COOKIE_DIRECTORY_NAME = "cookies"

/** The message shown when the persisted jar cannot be written. */
internal const val JAR_TOO_LARGE = "El archivo de cookies es demasiado grande"

private const val COOKIE_FILE_NAME = "cookies.txt"
private const val TEMPORARY_FILE_NAME = "cookies.txt.tmp"
private const val BACKUP_FILE_NAME = "cookies.txt.bak"
private const val IMPORT_MARKER_FILE_NAME = "imported-at"
private const val STORAGE_FAILURE = "No se pudieron guardar las cookies"

/** Netscape writes one cookie per line, in seven tab separated fields. */
private const val FIELDS = 7

/** The most a jar may hold before the picked file is treated as the wrong one. */
internal const val MAX_JAR_BYTES = 4 * 1024 * 1024

/** The marker a browser prepends to an http-only cookie, in front of the domain. */
private const val HTTP_ONLY_MARKER = "#HttpOnly_"

/** Every other line starting with this is a comment, including the jar's own header. */
private const val COMMENT_MARKER = "#"

/** The result of reading a jar as a Netscape cookie file. */
internal sealed interface JarParse {
    data class Valid(val cookieCount: Int) : JarParse
    data object Invalid : JarParse
}

/**
 * Parses a Netscape cookie jar, refusing the whole text when any cookie line is malformed.
 *
 * A jar may hold comments, blank lines, `#HttpOnly_` cookies and seven tab separated fields:
 * domain, include-subdomains flag, path, secure flag, expiry, name and value. The flags must be
 * TRUE or FALSE, the expiry a number when present, and empty values or a session expiry (empty)
 * are allowed. The syntax says nothing about whether the session is still alive.
 */
internal fun parseJar(text: String): JarParse {
    var count = 0
    for (line in text.lineSequence()) {
        if (line.isBlank()) continue
        val cookieLine = if (line.startsWith(HTTP_ONLY_MARKER)) {
            line.removePrefix(HTTP_ONLY_MARKER)
        } else {
            line
        }
        if (cookieLine.startsWith(COMMENT_MARKER)) continue
        if (!isCookieLine(cookieLine)) return JarParse.Invalid
        count++
    }
    return if (count == 0) JarParse.Invalid else JarParse.Valid(count)
}

/** Counts the cookies a jar holds, returning zero when the text does not parse. */
internal fun countIn(text: String): Int =
    (parseJar(text) as? JarParse.Valid)?.cookieCount ?: 0

/** Counts a jar file's cookies, treating an unreadable file as an empty one. */
internal fun countIn(file: File): Int =
    runCatching { countIn(file.readText()) }.getOrDefault(0)

private fun isCookieLine(line: String): Boolean {
    val fields = splitFields(line) ?: return false
    val domain = fields[0]
    val includeSubdomains = fields[1]
    val path = fields[2]
    val secure = fields[3]
    val expiry = fields[4]
    val name = fields[5]
    // fields[6] is the value: an empty value is a valid cookie.
    if (domain.isBlank() || path.isBlank() || name.isBlank()) return false
    if (!isBoolean(includeSubdomains) || !isBoolean(secure)) return false
    if (expiry.isNotEmpty() && expiry.toLongOrNull() == null) return false
    return true
}

private fun splitFields(line: String): List<String>? {
    val fields = ArrayList<String>(FIELDS)
    var start = 0
    while (true) {
        val tab = line.indexOf('\t', start)
        if (tab < 0) {
            fields.add(line.substring(start))
            break
        }
        fields.add(line.substring(start, tab))
        start = tab + 1
    }
    return fields.takeIf { it.size == FIELDS }
}

private fun isBoolean(field: String): Boolean =
    field.equals("TRUE", ignoreCase = true) || field.equals("FALSE", ignoreCase = true)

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
