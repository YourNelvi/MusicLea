package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.CookieStoreId

/**
 * Configuration for authenticating a service via an embedded WebView and capturing its cookies.
 *
 * @property storeId the isolated cookie store where captured cookies are saved.
 * @property loginUrl the page the user signs in on.
 * @property cookieUrls URLs queried in `CookieManager` after login completes.
 * @property cookieDomain Netscape domain written for captured cookies.
 * @property requiredCookieNames cookie names that prove a session is active (e.g. `sessionid`).
 */
data class WebLoginConfig(
    val storeId: CookieStoreId,
    val loginUrl: String,
    val cookieUrls: List<String>,
    val cookieDomain: String,
    val requiredCookieNames: Set<String>,
)

/**
 * Services that support in-app WebView sign-in to capture a Netscape `cookies.txt` jar.
 */
object WebLoginProviders {

    private val youtubeCookieUrls = listOf(
        "https://www.youtube.com",
        "https://music.youtube.com",
        "https://m.youtube.com",
    )

    private val youtubeRequiredCookies = setOf("SAPISID", "SID")

    private val configs = listOf(
        WebLoginConfig(
            storeId = CookieStoreId.YOUTUBE_MUSIC,
            loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://music.youtube.com/",
            cookieUrls = youtubeCookieUrls,
            cookieDomain = ".youtube.com",
            requiredCookieNames = youtubeRequiredCookies,
        ),
        WebLoginConfig(
            storeId = CookieStoreId.YOUTUBE,
            loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://www.youtube.com/",
            cookieUrls = youtubeCookieUrls,
            cookieDomain = ".youtube.com",
            requiredCookieNames = youtubeRequiredCookies,
        ),
        WebLoginConfig(
            storeId = CookieStoreId.INSTAGRAM,
            loginUrl = "https://www.instagram.com/accounts/login/",
            cookieUrls = listOf(
                "https://www.instagram.com",
                "https://i.instagram.com",
            ),
            cookieDomain = ".instagram.com",
            requiredCookieNames = setOf("sessionid"),
        ),
    ).associateBy { it.storeId }

    fun configFor(storeId: CookieStoreId): WebLoginConfig? = configs[storeId]

    fun isSupported(storeId: CookieStoreId): Boolean = configs.containsKey(storeId)
}
