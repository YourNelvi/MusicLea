package com.musiclea.app.domain.engine

import java.net.URI
import java.util.Locale

/**
 * The services that can keep their own cookie jar.
 *
 * Each record owns a directory under the app's private cookie root, so a jar imported for one
 * platform is never offered to another one. [directoryName] is the path segment the store uses.
 */
enum class CookieStoreId(val directoryName: String, val displayName: String) {
    YOUTUBE_MUSIC("youtube_music", "YouTube Music"),
    YOUTUBE("youtube", "YouTube"),
    FACEBOOK("facebook", "Facebook"),
    TIKTOK("tiktok", "TikTok"),
    INSTAGRAM("instagram", "Instagram"),
    PINTEREST("pinterest", "Pinterest"),
    X("x", "X"),
    REDDIT("reddit", "Reddit"),
    VIMEO("vimeo", "Vimeo"),
}

/**
 * Returns [id] plus any sibling store that shares the same account cookies (YouTube and YouTube
 * Music use the same Google account session).
 */
fun sharedSessionStoresFor(id: CookieStoreId): List<CookieStoreId> = when (id) {
    CookieStoreId.YOUTUBE,
    CookieStoreId.YOUTUBE_MUSIC,
    -> listOf(CookieStoreId.YOUTUBE, CookieStoreId.YOUTUBE_MUSIC)
    else -> listOf(id)
}

/**
 * What a cookie store currently holds for one service.
 *
 * [formatValid] is `null` when no jar exists. A syntactically valid jar only means the file can
 * be read by the engine; it does not mean the session inside is still alive.
 *
 * @property cookieCount how many cookies the jar holds, zero when there are none.
 * @property importedAtEpochMillis when the jar was imported, in epoch milliseconds, or null when
 *   the service holds no jar. It is the moment of the import and not the date the file carries, so
 *   a jar that was saved months ago and imported today counts as imported today.
 */
data class CookieStoreStatus(
    val storeId: CookieStoreId,
    val exists: Boolean,
    val importedAtEpochMillis: Long?,
    val byteCount: Long,
    val formatValid: Boolean?,
    val cookieCount: Int,
) {
    companion object {
        /**
         * What a service that holds no jar looks like.
         *
         * The store and the settings row both need this answer, and they must not drift apart:
         * one place saying "no jar" and the other saying "an empty jar" would show a session that
         * is not there.
         */
        fun absent(storeId: CookieStoreId): CookieStoreStatus = CookieStoreStatus(
            storeId = storeId,
            exists = false,
            importedAtEpochMillis = null,
            byteCount = 0L,
            formatValid = null,
            cookieCount = 0,
        )
    }
}

/**
 * Tells which service's cookie store a link belongs to.
 *
 * The rules are explicit host rules instead of relying on the extractor, because the engine has
 * to decide which jar to pass before it can ask the extractor anything. YouTube Music is checked
 * before YouTube: both share an extractor in yt-dlp, and a music.youtube.com link must still use
 * the YouTube Music store instead of the general YouTube one. A host that is not a known service
 * answers `null`, so the request stays anonymous instead of borrowing another platform's jar.
 */
fun cookieStoreIdFor(url: String): CookieStoreId? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme ?: return null
    if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
        return null
    }
    val host = uri.host
        ?.lowercase(Locale.ROOT)
        ?.trimEnd('.')
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    return when {
        host == "music.youtube.com" -> CookieStoreId.YOUTUBE_MUSIC
        hostMatches(host, "youtube.com") || hostMatches(host, "youtu.be") -> CookieStoreId.YOUTUBE
        hostMatches(host, "facebook.com") ||
            hostMatches(host, "fb.com") ||
            hostMatches(host, "fb.watch") -> CookieStoreId.FACEBOOK
        hostMatches(host, "tiktok.com") -> CookieStoreId.TIKTOK
        hostMatches(host, "instagram.com") || hostMatches(host, "instagr.am") -> CookieStoreId.INSTAGRAM
        PINTEREST_HOSTS.any { hostMatches(host, it) } -> CookieStoreId.PINTEREST
        hostMatches(host, "x.com") ||
            hostMatches(host, "twitter.com") ||
            hostMatches(host, "t.co") -> CookieStoreId.X
        hostMatches(host, "reddit.com") || hostMatches(host, "redd.it") -> CookieStoreId.REDDIT
        hostMatches(host, "vimeo.com") -> CookieStoreId.VIMEO
        else -> null
    }
}

private fun hostMatches(host: String, domain: String): Boolean =
    host == domain || host.endsWith(".$domain")

/**
 * Pinterest serves country domains beside pinterest.com. The list stays explicit instead of
 * matching any host that starts with "pinterest", so a cookie jar can never be routed to a
 * lookalike domain.
 */
private val PINTEREST_HOSTS = listOf(
    "pinterest.com",
    "pinterest.co.uk",
    "pinterest.com.ar",
    "pinterest.com.au",
    "pinterest.com.br",
    "pinterest.com.mx",
    "pinterest.ca",
    "pinterest.de",
    "pinterest.es",
    "pinterest.fr",
    "pinterest.ie",
    "pinterest.it",
    "pinterest.nl",
    "pinterest.pt",
    "pinterest.se",
    "pinterest.at",
    "pinterest.be",
    "pinterest.ch",
    "pinterest.cl",
    "pinterest.co",
    "pinterest.co.kr",
    "pinterest.co.nz",
    "pinterest.cz",
    "pinterest.dk",
    "pinterest.fi",
    "pinterest.gr",
    "pinterest.hu",
    "pinterest.jp",
    "pinterest.no",
    "pinterest.ph",
    "pinterest.pl",
    "pinterest.ro",
    "pinterest.sg",
    "pinterest.sk",
    "pinterest.com.co",
    "pinterest.com.ph",
    "pinterest.com.tr",
    "pinterest.com.vn",
    "pin.it",
)
