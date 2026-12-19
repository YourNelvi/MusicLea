package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.sharedSessionStoresFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLoginProvidersTest {

    @Test
    fun `supports youtube, youtube music and instagram web login`() {
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.YOUTUBE_MUSIC))
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.YOUTUBE))
        assertTrue(WebLoginProviders.isSupported(CookieStoreId.INSTAGRAM))

        val ytMusic = WebLoginProviders.configFor(CookieStoreId.YOUTUBE_MUSIC)
        val youtube = WebLoginProviders.configFor(CookieStoreId.YOUTUBE)
        val instagram = WebLoginProviders.configFor(CookieStoreId.INSTAGRAM)

        assertNotNull(ytMusic)
        assertNotNull(youtube)
        assertNotNull(instagram)
        assertEquals(".youtube.com", ytMusic?.cookieDomain)
        assertEquals(".youtube.com", youtube?.cookieDomain)
        assertEquals(".instagram.com", instagram?.cookieDomain)
        assertEquals(setOf("SAPISID", "SID"), ytMusic?.requiredCookieNames)
        assertEquals(setOf("SAPISID", "SID"), youtube?.requiredCookieNames)
        assertEquals(setOf("sessionid"), instagram?.requiredCookieNames)
    }

    @Test
    fun `youtube and youtube music share the same session stores`() {
        val expected = setOf(CookieStoreId.YOUTUBE, CookieStoreId.YOUTUBE_MUSIC)
        assertEquals(expected, sharedSessionStoresFor(CookieStoreId.YOUTUBE).toSet())
        assertEquals(expected, sharedSessionStoresFor(CookieStoreId.YOUTUBE_MUSIC).toSet())
        assertEquals(listOf(CookieStoreId.INSTAGRAM), sharedSessionStoresFor(CookieStoreId.INSTAGRAM))
    }
}
