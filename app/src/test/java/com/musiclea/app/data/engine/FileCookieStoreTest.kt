package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileCookieStoreTest {

    private val directory = File(
        System.getProperty("java.io.tmpdir"),
        "musiclea-cookies-${System.nanoTime()}",
    )

    @Test
    fun `a jar counts only the cookies and not its comments`() {
        val store = FileCookieStore(directory)

        val result = store.import(JAR)

        assertEquals(CookieImport.Imported(2), result)
        assertEquals(2, store.count())
        assertTrue(store.file()?.isFile == true)
    }

    @Test
    fun `the file the engine reads is where the jar was written`() {
        val store = FileCookieStore(directory)

        store.import(JAR)

        assertEquals(File(directory, "cookies.txt"), store.file())
    }

    @Test
    fun `a jar written before the app started is still read`() {
        directory.mkdirs()
        File(directory, "cookies.txt").writeText(JAR)

        val store = FileCookieStore(directory)

        assertEquals(2, store.count())
        assertTrue(store.file()?.isFile == true)
    }

    @Test
    fun `a file that is not a jar is rejected and nothing is stored`() {
        val store = FileCookieStore(directory)

        val result = store.import("""{"cookies": [{"name": "SID"}]}""")

        assertEquals(CookieImport.NotNetscape, result)
        assertEquals(0, store.count())
        assertNull(store.file())
    }

    @Test
    fun `a line missing a field is not a cookie`() {
        val store = FileCookieStore(directory)

        val result = store.import(".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSID")

        assertEquals(CookieImport.NotNetscape, result)
    }

    @Test
    fun `nothing handed over is reported as empty`() {
        val store = FileCookieStore(directory)

        assertEquals(CookieImport.Empty, store.import(null))
        assertEquals(CookieImport.Empty, store.import("   "))
        assertEquals(0, store.count())
    }

    @Test
    fun `a rejected import keeps the jar that was already there`() {
        val store = FileCookieStore(directory)
        store.import(JAR)

        store.import("not a jar")

        assertEquals(2, store.count())
    }

    @Test
    fun `a second import replaces the first`() {
        val store = FileCookieStore(directory)
        store.import(JAR)

        store.import(ONE_COOKIE)

        assertEquals(1, store.count())
        assertEquals(ONE_COOKIE, store.file()?.readText())
    }

    @Test
    fun `clearing forgets the jar`() {
        val store = FileCookieStore(directory)
        store.import(JAR)

        store.clear()

        assertEquals(0, store.count())
        assertNull(store.file())
        assertTrue(!File(directory, "cookies.txt").exists())
    }

    @Test
    fun `a stored jar leaves no half written file behind`() {
        val store = FileCookieStore(directory)

        store.import(JAR)

        val leftovers = directory.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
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
        val store = FileCookieStore(directory)
        store.import(JAR)
        // A directory where the temporary file belongs makes the write fail before the move.
        File(directory, "cookies.txt.tmp").mkdirs()

        val result = store.import(ONE_COOKIE)

        assertTrue("a failed store was reported as an import", result is CookieImport.Failed)
        assertEquals("the stored jar was lost", 2, store.count())
        assertEquals(JAR, store.file()?.readText())
        assertTrue(
            "a temporary file survived the failed import",
            !File(directory, "cookies.txt.tmp").exists(),
        )
    }

    @Test
    fun `a jar within the size a jar can be is read whole`() {
        assertEquals(JAR, JAR.byteInputStream().readJarText())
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
