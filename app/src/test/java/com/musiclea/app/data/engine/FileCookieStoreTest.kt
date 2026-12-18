package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.CookieStoreStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class FileCookieStoreTest {

    private val root = File(
        System.getProperty("java.io.tmpdir"),
        "musiclea-cookies-${System.nanoTime()}",
    )

    @Test
    fun `a jar counts only the cookies and not its comments`() {
        val store = FileCookieStore(root)

        val result = store.import(CookieStoreId.INSTAGRAM, JAR)

        assertEquals(CookieImport.Imported(2), result)
        assertEquals(2, store.count(CookieStoreId.INSTAGRAM))
        assertTrue(store.file(CookieStoreId.INSTAGRAM)?.isFile == true)
    }

    @Test
    fun `each service stores its jar in its own directory`() {
        val store = FileCookieStore(root)

        CookieStoreId.entries.forEach { id ->
            assertEquals(CookieImport.Imported(2), store.import(id, JAR))
            assertEquals(
                File(File(root, id.directoryName), "cookies.txt"),
                store.file(id),
            )
        }
    }

    @Test
    fun `a jar written before the app started is still read`() {
        val directory = File(root, CookieStoreId.YOUTUBE.directoryName).apply { mkdirs() }
        File(directory, "cookies.txt").writeText(JAR)

        val store = FileCookieStore(root)

        assertEquals(2, store.count(CookieStoreId.YOUTUBE))
        assertTrue(store.file(CookieStoreId.YOUTUBE)?.isFile == true)
    }

    @Test
    fun `the legacy global jar is never read or touched`() {
        root.mkdirs()
        val legacy = File(root, "cookies.txt").apply { writeText(JAR) }
        val store = FileCookieStore(root)

        CookieStoreId.entries.forEach { id ->
            assertEquals(0, store.count(id))
            assertNull(store.file(id))
            assertFalse(store.status(id).exists)
        }

        store.import(CookieStoreId.INSTAGRAM, ONE_COOKIE)
        store.clear(CookieStoreId.INSTAGRAM)

        assertEquals(JAR, legacy.readText())
    }

    @Test
    fun `a file that is not a jar is rejected and nothing is stored`() {
        val store = FileCookieStore(root)

        val result = store.import(CookieStoreId.INSTAGRAM, """{"cookies": [{"name": "SID"}]}""")

        assertEquals(CookieImport.NotNetscape, result)
        assertEquals(0, store.count(CookieStoreId.INSTAGRAM))
        assertNull(store.file(CookieStoreId.INSTAGRAM))
    }

    @Test
    fun `a line missing a field is not a cookie`() {
        val store = FileCookieStore(root)

        val result = store.import(
            CookieStoreId.YOUTUBE,
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSID",
        )

        assertEquals(CookieImport.NotNetscape, result)
    }

    @Test
    fun `a line with an extra field is not a cookie`() {
        val store = FileCookieStore(root)

        val result = store.import(CookieStoreId.YOUTUBE, "$ONE_COOKIE\textra")

        assertEquals(CookieImport.NotNetscape, result)
    }

    @Test
    fun `a malformed line rejects the whole jar instead of dropping it`() {
        val store = FileCookieStore(root)
        val mixed = listOf(
            ONE_COOKIE,
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSID",
        ).joinToString("\n")

        val result = store.import(CookieStoreId.YOUTUBE, mixed)

        assertEquals(CookieImport.NotNetscape, result)
        assertEquals(0, store.count(CookieStoreId.YOUTUBE))
        assertNull(store.file(CookieStoreId.YOUTUBE))
    }

    @Test
    fun `the fields the format defines are validated`() {
        val store = FileCookieStore(root)

        listOf(
            ".youtube.com\tYES\t/\tTRUE\t1812753600\tSID\tabc",
            ".youtube.com\tTRUE\t/\tTRUE\tsoon\tSID\tabc",
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\t\tabc",
            "\tTRUE\t/\tTRUE\t1812753600\tSID\tabc",
            ".youtube.com\tTRUE\t\tTRUE\t1812753600\tSID\tabc",
        ).forEach { line ->
            assertEquals(line, CookieImport.NotNetscape, store.import(CookieStoreId.YOUTUBE, line))
        }
    }

    @Test
    fun `an empty value and a session expiry are accepted`() {
        val store = FileCookieStore(root)

        val emptyValue = store.import(
            CookieStoreId.INSTAGRAM,
            ".instagram.com\tTRUE\t/\tTRUE\t1812753600\tSID\t",
        )
        val sessionExpiry = store.import(
            CookieStoreId.TIKTOK,
            ".tiktok.com\tTRUE\t/\tTRUE\t\tSID\tabc",
        )

        assertEquals(CookieImport.Imported(1), emptyValue)
        assertEquals(CookieImport.Imported(1), sessionExpiry)
    }

    @Test
    fun `a jar with only comments is not a jar`() {
        val store = FileCookieStore(root)

        val result = store.import(
            CookieStoreId.REDDIT,
            "# Netscape HTTP Cookie File\n# only comments\n",
        )

        assertEquals(CookieImport.NotNetscape, result)
    }

    @Test
    fun `nothing handed over is reported as empty`() {
        val store = FileCookieStore(root)

        assertEquals(CookieImport.Empty, store.import(CookieStoreId.INSTAGRAM, null))
        assertEquals(CookieImport.Empty, store.import(CookieStoreId.INSTAGRAM, "   "))
        assertEquals(0, store.count(CookieStoreId.INSTAGRAM))
    }

    @Test
    fun `a rejected import keeps the jar that was already there`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)

        store.import(CookieStoreId.INSTAGRAM, "not a jar")

        assertEquals(2, store.count(CookieStoreId.INSTAGRAM))
        assertEquals(JAR, store.file(CookieStoreId.INSTAGRAM)?.readText())
    }

    @Test
    fun `a second import replaces the first`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)

        store.import(CookieStoreId.INSTAGRAM, ONE_COOKIE)

        assertEquals(1, store.count(CookieStoreId.INSTAGRAM))
        assertEquals(ONE_COOKIE, store.file(CookieStoreId.INSTAGRAM)?.readText())
    }

    @Test
    fun `an oversized jar is refused whole and keeps the previous jar`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)
        val oversized = "$JAR\n# ${"a".repeat(MAX_JAR_BYTES)}"

        val result = store.import(CookieStoreId.INSTAGRAM, oversized)

        assertTrue(result is CookieImport.Failed)
        assertEquals(JAR_TOO_LARGE, (result as CookieImport.Failed).reason)
        assertEquals(2, store.count(CookieStoreId.INSTAGRAM))
        assertEquals(JAR, store.file(CookieStoreId.INSTAGRAM)?.readText())
    }

    @Test
    fun `clearing one service forgets only its jar`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)
        store.import(CookieStoreId.TIKTOK, ONE_COOKIE)

        assertTrue(store.clear(CookieStoreId.INSTAGRAM))

        assertEquals(0, store.count(CookieStoreId.INSTAGRAM))
        assertNull(store.file(CookieStoreId.INSTAGRAM))
        assertFalse(File(File(root, "instagram"), "cookies.txt").exists())
        assertEquals(1, store.count(CookieStoreId.TIKTOK))
        assertEquals(ONE_COOKIE, store.file(CookieStoreId.TIKTOK)?.readText())
        assertTrue(store.clear(CookieStoreId.INSTAGRAM))
    }

    @Test
    fun `a stored jar leaves no half written file behind`() {
        val store = FileCookieStore(root)

        store.import(CookieStoreId.INSTAGRAM, JAR)

        val leftovers = File(root, "instagram").listFiles().orEmpty()
            .filter { it.name.endsWith(".tmp") || it.name.endsWith(".bak") }
        assertTrue("a temporary file survived the import", leftovers.isEmpty())
    }

    @Test
    fun `a file larger than a jar is not read`() {
        val oversized = ByteArray(MAX_JAR_BYTES + 1) { 'a'.code.toByte() }

        assertNull(oversized.inputStream().readJarText())
    }

    @Test
    fun `a file of exactly the largest jar size is read whole`() {
        val exact = ByteArray(MAX_JAR_BYTES) { 'a'.code.toByte() }

        assertEquals(MAX_JAR_BYTES, exact.inputStream().readJarText()?.length)
    }

    @Test
    fun `a storage failure keeps the jar that was already there`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)
        val serviceDirectory = File(root, "instagram")
        // A directory where the temporary file belongs makes the write fail before the move.
        File(serviceDirectory, "cookies.txt.tmp").mkdirs()

        val result = store.import(CookieStoreId.INSTAGRAM, ONE_COOKIE)

        assertTrue("a failed store was reported as an import", result is CookieImport.Failed)
        assertEquals("the stored jar was lost", 2, store.count(CookieStoreId.INSTAGRAM))
        assertEquals(JAR, store.file(CookieStoreId.INSTAGRAM)?.readText())
        assertTrue(
            "a temporary file survived the failed import",
            !File(serviceDirectory, "cookies.txt.tmp").exists(),
        )
    }

    @Test
    fun `an interruption while replacing keeps the jar that was already there`() {
        val serviceDirectory = File(root, CookieStoreId.INSTAGRAM.directoryName).apply { mkdirs() }
        val target = File(serviceDirectory, "cookies.txt").apply { writeText(JAR) }
        val store = FileCookieStore(root) { _, _ -> throw IOException("interrupted") }

        val result = store.import(CookieStoreId.INSTAGRAM, ONE_COOKIE)

        assertTrue("an interrupted replace was reported as an import", result is CookieImport.Failed)
        assertEquals(JAR, target.readText())
        assertEquals(2, store.count(CookieStoreId.INSTAGRAM))
        assertFalse(File(serviceDirectory, "cookies.txt.tmp").exists())
        assertFalse(File(serviceDirectory, "cookies.txt.bak").exists())
    }

    @Test
    fun `the status describes what the service holds`() {
        val store = FileCookieStore(root)

        val missing = store.status(CookieStoreId.INSTAGRAM)
        assertFalse(missing.exists)
        assertNull(missing.importedAtEpochMillis)
        assertEquals(0L, missing.byteCount)
        assertNull(missing.formatValid)

        store.import(CookieStoreId.INSTAGRAM, JAR)

        val stored = store.status(CookieStoreId.INSTAGRAM)
        assertTrue(stored.exists)
        assertNotNull(stored.importedAtEpochMillis)
        assertEquals(JAR.toByteArray(Charsets.UTF_8).size.toLong(), stored.byteCount)
        assertEquals(true, stored.formatValid)
    }

    @Test
    fun `the status reports when the jar was imported and not when the file was touched`() {
        val store = FileCookieStore(root)
        val importedAfter = System.currentTimeMillis()

        store.import(CookieStoreId.INSTAGRAM, JAR)
        // The jar the user picked carries the date it was saved, not the date it was imported.
        val jar = File(File(root, CookieStoreId.INSTAGRAM.directoryName), "cookies.txt")
        jar.setLastModified(1_000_000_000_000L)

        val status = store.status(CookieStoreId.INSTAGRAM)

        val importedAt = status.importedAtEpochMillis
            ?: throw AssertionError("the status reported no import time")
        assertTrue(
            "the status reported the file's modification date: $importedAt",
            importedAt >= importedAfter,
        )
    }

    @Test
    fun `clearing the service forgets when the jar was imported`() {
        val store = FileCookieStore(root)
        store.import(CookieStoreId.INSTAGRAM, JAR)

        assertTrue(store.clear(CookieStoreId.INSTAGRAM))

        assertNull(store.status(CookieStoreId.INSTAGRAM).importedAtEpochMillis)
    }

    @Test
    fun `a service without a jar is described the same way everywhere`() {
        val store = FileCookieStore(root)

        assertEquals(
            CookieStoreStatus.absent(CookieStoreId.INSTAGRAM),
            store.status(CookieStoreId.INSTAGRAM),
        )
    }

    @Test
    fun `a corrupted jar on disk is reported invalid and not offered to the engine`() {
        val serviceDirectory = File(root, "instagram").apply { mkdirs() }
        File(serviceDirectory, "cookies.txt").writeText("not a jar")
        val store = FileCookieStore(root)

        val status = store.status(CookieStoreId.INSTAGRAM)

        assertTrue(status.exists)
        assertEquals(false, status.formatValid)
        assertEquals(0, store.count(CookieStoreId.INSTAGRAM))
        assertNull(store.file(CookieStoreId.INSTAGRAM))
    }

    @Test
    fun `a jar within the size a jar can be is read whole`() {
        assertEquals(JAR, JAR.byteInputStream().readJarText())
    }

    @Test
    fun `a failed clear keeps the backup intact`() {
        val serviceDirectory = File(root, CookieStoreId.INSTAGRAM.directoryName).apply { mkdirs() }
        // A non-empty directory at the target path cannot be deleted by File.delete().
        val blocker = File(serviceDirectory, "cookies.txt").apply { mkdirs() }
        File(blocker, "child").writeText("keep")
        val backup = File(serviceDirectory, "cookies.txt.bak").apply { writeText(JAR) }
        val store = FileCookieStore(root)

        val removed = store.clear(CookieStoreId.INSTAGRAM)

        assertFalse(removed)
        assertTrue("backup should stay on disk when target could not be removed", backup.isFile)
        assertEquals(JAR, backup.readText())
    }

    @Test
    fun `replaceJar preserves the backup and records suppressed error when restore fails`() {
        val serviceDirectory = File(root, CookieStoreId.INSTAGRAM.directoryName).apply { mkdirs() }
        val source = File(serviceDirectory, "cookies.txt.tmp").apply { writeText(ONE_COOKIE) }
        val target = File(serviceDirectory, "cookies.txt").apply { writeText(JAR) }
        val backup = File(serviceDirectory, "cookies.txt.bak")

        var caught: IOException? = null
        try {
            replaceJar(
                source = source,
                target = target,
                move = { _, dest ->
                    // Simulate a failed replacement that removed the old target.
                    dest.delete()
                    throw IOException("disk full")
                },
                restore = { _, _ -> throw IOException("restore failed") },
            )
        } catch (error: IOException) {
            caught = error
        }

        assertNotNull(caught)
        assertTrue("backup must not be deleted when restore failed", backup.isFile)
        assertEquals(JAR, backup.readText())
        assertEquals(1, caught!!.suppressed.size)
        assertEquals("restore failed", caught.suppressed.single().message)
    }

    private companion object {
        /** A jar as a browser exports it: a header, blank lines, comments and cookies. */
        val JAR = listOf(
            "# Netscape HTTP Cookie File",
            "# https://curl.se/docs/http-cookies.html",
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSID\tabc",
            "",
            "#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t1812753600\tHSID\tdef",
        ).joinToString("\n")

        val ONE_COOKIE = ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSID\tabc"
    }
}
