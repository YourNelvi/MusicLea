package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Mandatory isolation and security invariants from Spec S10 and §15.
 *
 * These tests pin the cross-platform boundaries on a real filesystem cookie store: importing or
 * deleting one platform's cookies never reaches another platform, the legacy global jar stays
 * untouched, exact size ceilings are enforced, and no cookie or token values leak into user-facing
 * errors or import results.
 */
class SessionSecurityAndIsolationTest {

    private val root = File(
        System.getProperty("java.io.tmpdir"),
        "musiclea-s10-${System.nanoTime()}",
    )

    @Test
    fun `importing instagram cookies never reaches tiktok or facebook requests`() {
        val store = FileCookieStore(root)
        val destination = createTempDirectory()
        val options = DownloadOptions()

        assertEquals(CookieImport.Imported(1), store.import(CookieStoreId.INSTAGRAM, INSTAGRAM_JAR))

        val instagramAuth = engineAuthFor("https://www.instagram.com/reel/Df76ZRDq6W7/", store)
        val tiktokAuth = engineAuthFor("https://www.tiktok.com/@scout2015/video/6718335390845095173", store)
        val facebookAuth = engineAuthFor("https://www.facebook.com/share/r/1A27RnvUdP/", store)

        assertNotNull(instagramAuth.cookieFile)
        assertNull(tiktokAuth.cookieFile)
        assertNull(facebookAuth.cookieFile)

        val tiktokRequests = resolveArguments(tiktokAuth) +
            downloadArguments(audioPlan(options), options, destination, tiktokAuth) +
            videoDownloadArguments(videoPlan(options), options, destination, tiktokAuth) +
            listSubtitlesArguments(tiktokAuth)
        val facebookRequests = resolveArguments(facebookAuth) +
            downloadArguments(audioPlan(options), options, destination, facebookAuth) +
            videoDownloadArguments(videoPlan(options), options, destination, facebookAuth) +
            listSubtitlesArguments(facebookAuth)

        assertFalse(tiktokRequests.any { it.first == "--cookies" })
        assertFalse(facebookRequests.any { it.first == "--cookies" })
    }

    @Test
    fun `youtube music and youtube stay isolated while the legacy global jar remains untouched`() {
        root.mkdirs()
        val legacy = File(root, "cookies.txt").apply { writeText(LEGACY_YTM_JAR) }
        val store = FileCookieStore(root)

        assertEquals(CookieImport.Imported(1), store.import(CookieStoreId.YOUTUBE_MUSIC, YTM_JAR))
        assertEquals(CookieImport.Imported(1), store.import(CookieStoreId.YOUTUBE, YT_JAR))
        assertEquals(CookieImport.Imported(1), store.import(CookieStoreId.INSTAGRAM, INSTAGRAM_JAR))

        val ytmFile = cookieFileFor("https://music.youtube.com/watch?v=abc", store)
        val ytFile = cookieFileFor("https://www.youtube.com/watch?v=abc", store)

        assertEquals(File(File(root, "youtube_music"), "cookies.txt"), ytmFile)
        assertEquals(File(File(root, "youtube"), "cookies.txt"), ytFile)
        assertEquals(YTM_JAR, ytmFile?.readText())
        assertEquals(YT_JAR, ytFile?.readText())

        assertTrue(store.clear(CookieStoreId.YOUTUBE))

        assertNull(cookieFileFor("https://www.youtube.com/watch?v=abc", store))
        assertEquals(YTM_JAR, cookieFileFor("https://music.youtube.com/watch?v=abc", store)?.readText())
        assertEquals(LEGACY_YTM_JAR, legacy.readText())
    }

    @Test
    fun `a valid jar of exactly the size ceiling is accepted and one byte over is refused`() {
        val store = FileCookieStore(root)
        val exactJar = jarWithExactByteLength(MAX_JAR_BYTES)
        val overJar = jarWithExactByteLength(MAX_JAR_BYTES + 1)

        assertEquals(MAX_JAR_BYTES, exactJar.toByteArray(Charsets.UTF_8).size)
        assertEquals(MAX_JAR_BYTES + 1, overJar.toByteArray(Charsets.UTF_8).size)

        assertEquals(CookieImport.Imported(1), store.import(CookieStoreId.INSTAGRAM, exactJar))
        val rejected = store.import(CookieStoreId.INSTAGRAM, overJar)

        assertEquals(CookieImport.Failed(JAR_TOO_LARGE), rejected)
        assertEquals(exactJar, store.file(CookieStoreId.INSTAGRAM)?.readText())
    }

    @Test
    fun `engine failures never expose cookie values or bearer tokens in the user message`() {
        val secretCookie = "sessionid=SUPER_SECRET_COOKIE_999"
        val secretToken = "Bearer eyJhbGciOiJIUzI1NiJ9.SECRET_PAYLOAD"
        val raw = RuntimeException(
            "ERROR: [Instagram] Login required while sending Cookie: $secretCookie and Authorization: $secretToken",
        )

        val failure = engineFailure(raw, sessionConfigured = true)

        assertFalse(failure.message.orEmpty().contains("SUPER_SECRET_COOKIE_999"))
        assertFalse(failure.message.orEmpty().contains("SECRET_PAYLOAD"))
        assertFalse(failure.message.orEmpty().contains("Bearer"))
    }

    @Test
    fun `import results and store status never expose cookie names or values`() {
        val store = FileCookieStore(root)
        val secretJar = ".instagram.com\tTRUE\t/\tTRUE\t1812753600\tsessionid\tTOP_SECRET_VALUE_42"

        val imported = store.import(CookieStoreId.INSTAGRAM, secretJar)
        val status = store.status(CookieStoreId.INSTAGRAM)

        assertFalse(imported.toString().contains("TOP_SECRET_VALUE_42"))
        assertFalse(imported.toString().contains("sessionid"))
        assertFalse(status.toString().contains("TOP_SECRET_VALUE_42"))
        assertFalse(status.toString().contains("sessionid"))
    }

    private fun jarWithExactByteLength(totalBytes: Int): String {
        val header = "# Netscape HTTP Cookie File\n"
        val cookieLine = ".instagram.com\tTRUE\t/\tTRUE\t1812753600\tSID\tabc\n"
        val paddingPrefix = "# "
        val paddingLength = totalBytes - header.length - cookieLine.length - paddingPrefix.length - 1
        require(paddingLength >= 0)
        return buildString(totalBytes) {
            append(header)
            append(paddingPrefix)
            repeat(paddingLength) { append('a') }
            append('\n')
            append(cookieLine)
        }
    }

    private fun createTempDirectory(): File =
        File(System.getProperty("java.io.tmpdir"), "musiclea-s10-out-${System.nanoTime()}")
            .apply { mkdirs() }

    private companion object {
        const val INSTAGRAM_JAR =
            ".instagram.com\tTRUE\t/\tTRUE\t1812753600\tsessionid\tig_value"
        const val YTM_JAR =
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSAPISID\tytm_value"
        const val YT_JAR =
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSAPISID\tyt_value"
        const val LEGACY_YTM_JAR =
            ".youtube.com\tTRUE\t/\tTRUE\t1812753600\tSAPISID\tlegacy_untouched"
    }
}
