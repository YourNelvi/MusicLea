package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.CookieStoreId

/**
 * What the official side of a service allows this app to do.
 *
 * @param supported whether an official OAuth flow exists for this app's use case.
 * @param reason why it does or does not; the reason names the platform's own limits and never
 * carries anything private.
 */
data class OAuthSupport(
    val storeId: CookieStoreId,
    val supported: Boolean,
    val reason: String,
)

/**
 * The official OAuth support of each service.
 *
 * The app reads pages the user can already reach and saves the media behind them. None of the
 * supported services offers an official OAuth flow for that: their OAuth grants access to the
 * user's own data through their own API, and none of those APIs returns the media of other
 * people's content. The engine makes the question moot on its side as well, because yt-dlp reads
 * a cookie file and nothing else.
 *
 * The list stays explicit instead of empty by accident: a service that gains a real official
 * flow enters here, and only then does the app offer "Connect account" for it. A service that
 * enters this list must use Authorization Code with PKCE, validate the `state`, use a redirect
 * URI configured for the app, ship no client secret inside the APK, keep its tokens in the
 * Android Keystore, ask for the smallest scopes, and refresh or revoke only what the provider
 * allows.
 */
object OAuthProviders {

    private val support = listOf(
        OAuthSupport(
            CookieStoreId.YOUTUBE_MUSIC,
            supported = false,
            reason = "The YouTube API authorizes metadata, not media downloads, and its terms do " +
                "not allow downloading audiovisual content through the API.",
        ),
        OAuthSupport(
            CookieStoreId.YOUTUBE,
            supported = false,
            reason = "The YouTube API authorizes metadata, not media downloads, and its terms do " +
                "not allow downloading audiovisual content through the API.",
        ),
        OAuthSupport(
            CookieStoreId.FACEBOOK,
            supported = false,
            reason = "Facebook Login authorizes the Graph API for the user's own account; it does " +
                "not authorize downloading media from the platform.",
        ),
        OAuthSupport(
            CookieStoreId.TIKTOK,
            supported = false,
            reason = "TikTok's Login Kit authorizes publishing and basic profile data for the " +
                "user's own account; it does not authorize downloading media.",
        ),
        OAuthSupport(
            CookieStoreId.INSTAGRAM,
            supported = false,
            reason = "Instagram's Graph API exposes the user's own media and insights; it does not " +
                "authorize downloading media from the platform.",
        ),
        OAuthSupport(
            CookieStoreId.PINTEREST,
            supported = false,
            reason = "Pinterest's API returns pin metadata for the user's own account; it does " +
                "not expose a media download for arbitrary pins.",
        ),
        OAuthSupport(
            CookieStoreId.X,
            supported = false,
            reason = "X offers OAuth 2.0 for its API, but that API covers posts and user data; it " +
                "does not authorize downloading media from the platform.",
        ),
        OAuthSupport(
            CookieStoreId.REDDIT,
            supported = false,
            reason = "Reddit's OAuth grants API access to the user's own account; it does not " +
                "authorize downloading media from the platform.",
        ),
        OAuthSupport(
            CookieStoreId.VIMEO,
            supported = false,
            reason = "Vimeo authorizes its API for the user's own account; it does not authorize " +
                "downloading media from the platform.",
        ),
    ).associateBy { it.storeId }

    /** What the official side of a service allows. */
    fun supportFor(storeId: CookieStoreId): OAuthSupport = support.getValue(storeId)

    /** The services where "Connect account" may be offered. Empty in this release. */
    val enabled: List<CookieStoreId> = support.values.filter { it.supported }.map { it.storeId }
}
