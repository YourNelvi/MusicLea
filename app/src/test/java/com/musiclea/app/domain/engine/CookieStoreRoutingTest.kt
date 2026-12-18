package com.musiclea.app.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CookieStoreRoutingTest {

    @Test
    fun `every service has its own record and directory`() {
        assertEquals(
            listOf(
                "youtube_music",
                "youtube",
                "facebook",
                "tiktok",
                "instagram",
                "pinterest",
                "x",
                "reddit",
                "vimeo",
            ),
            CookieStoreId.entries.map { it.directoryName },
        )
    }

    @Test
    fun `youtube music and youtube are separate stores`() {
        assertEquals(
            CookieStoreId.YOUTUBE_MUSIC,
            cookieStoreIdFor("https://music.youtube.com/watch?v=abc"),
        )
        assertEquals(
            CookieStoreId.YOUTUBE,
            cookieStoreIdFor("https://www.youtube.com/watch?v=abc"),
        )
        assertEquals(
            CookieStoreId.YOUTUBE,
            cookieStoreIdFor("https://youtu.be/abc"),
        )
    }

    @Test
    fun `each platform maps to its own store`() {
        val cases = mapOf(
            "https://www.facebook.com/watch?v=1" to CookieStoreId.FACEBOOK,
            "https://fb.watch/abc/" to CookieStoreId.FACEBOOK,
            "https://www.tiktok.com/@someone/video/1" to CookieStoreId.TIKTOK,
            "https://vm.tiktok.com/abc/" to CookieStoreId.TIKTOK,
            "https://www.instagram.com/reel/abc/" to CookieStoreId.INSTAGRAM,
            "https://www.pinterest.com/pin/1/" to CookieStoreId.PINTEREST,
            "https://pin.it/abc" to CookieStoreId.PINTEREST,
            "https://x.com/someone/status/1" to CookieStoreId.X,
            "https://twitter.com/someone/status/1" to CookieStoreId.X,
            "https://www.reddit.com/r/music/comments/abc/" to CookieStoreId.REDDIT,
            "https://redd.it/abc" to CookieStoreId.REDDIT,
            "https://vimeo.com/12345" to CookieStoreId.VIMEO,
        )

        cases.forEach { (url, expected) ->
            assertEquals(url, expected, cookieStoreIdFor(url))
        }
    }

    @Test
    fun `subdomains route to their platform`() {
        assertEquals(CookieStoreId.FACEBOOK, cookieStoreIdFor("https://m.facebook.com/watch?v=1"))
        assertEquals(CookieStoreId.TIKTOK, cookieStoreIdFor("https://vt.tiktok.com/abc/"))
        assertEquals(CookieStoreId.REDDIT, cookieStoreIdFor("https://old.reddit.com/r/music/"))
        assertEquals(CookieStoreId.VIMEO, cookieStoreIdFor("https://player.vimeo.com/video/1"))
    }

    @Test
    fun `a host that only looks like a platform gets no store`() {
        assertNull(cookieStoreIdFor("https://notyoutube.com/watch?v=abc"))
        assertNull(cookieStoreIdFor("https://youtube.com.evil.example/watch?v=abc"))
        assertNull(cookieStoreIdFor("https://pinterest.evil.example/pin/1"))
        assertNull(cookieStoreIdFor("https://evil.example/tiktok.com"))
    }

    @Test
    fun `an unknown or invalid link has no store`() {
        assertNull(cookieStoreIdFor("https://example.com/video"))
        assertNull(cookieStoreIdFor("not a url"))
        assertNull(cookieStoreIdFor("ftp://youtube.com/watch?v=abc"))
        assertNull(cookieStoreIdFor(""))
    }

    @Test
    fun `host case and a trailing dot are ignored`() {
        assertEquals(CookieStoreId.YOUTUBE, cookieStoreIdFor("https://WWW.YouTube.COM/watch?v=1"))
        assertEquals(CookieStoreId.YOUTUBE_MUSIC, cookieStoreIdFor("https://Music.YouTube.com./watch?v=1"))
    }

    @Test
    fun `the store status starts empty`() {
        val status = CookieStoreStatus(
            storeId = CookieStoreId.INSTAGRAM,
            exists = false,
            importedAtEpochMillis = null,
            byteCount = 0,
            formatValid = null,
            cookieCount = 0,
        )

        assertEquals(CookieStoreId.INSTAGRAM, status.storeId)
        assertEquals(0L, status.byteCount)
        assertNull(status.importedAtEpochMillis)
        assertNull(status.formatValid)
    }
}
