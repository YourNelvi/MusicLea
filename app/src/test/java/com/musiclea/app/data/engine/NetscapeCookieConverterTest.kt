package com.musiclea.app.data.engine

import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.session.WebLoginProviders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetscapeCookieConverterTest {

    @Test
    fun `detects required session cookie across headers`() {
        val headers = listOf(
            "csrftoken=abc; mid=xyz",
            "ds_user_id=12345; sessionid=secret_session_value",
        )

        assertTrue(NetscapeCookieConverter.hasRequiredCookies(headers, setOf("sessionid")))
        assertFalse(NetscapeCookieConverter.hasRequiredCookies(listOf("csrftoken=abc"), setOf("sessionid")))
        assertFalse(NetscapeCookieConverter.hasRequiredCookies(listOf("sessionid="), setOf("sessionid")))
    }

    @Test
    fun `produces a Netscape jar accepted by FileCookieStore`() {
        val jar = NetscapeCookieConverter.toNetscapeJar(
            domain = ".instagram.com",
            headers = listOf("csrftoken=abc; sessionid=tok123"),
            nowEpochSeconds = 1_700_000_000L,
        )

        assertNotNull(jar)
        val parsed = parseJar(jar!!)
        assertEquals(JarParse.Valid(2), parsed)
        assertTrue(jar.contains(".instagram.com\tTRUE\t/\tTRUE\t"))
    }

    @Test
    fun `returns null when no cookies are present`() {
        assertNull(NetscapeCookieConverter.toNetscapeJar(".instagram.com", listOf(null, "   ")))
    }

    @Test
    fun `youtube, youtube music and instagram support in-app web login`() {
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.INSTAGRAM))
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.YOUTUBE))
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.YOUTUBE_MUSIC))
        assertFalse(WebLoginProviders.isSupported(CookieStoreId.TIKTOK))
    }
}
