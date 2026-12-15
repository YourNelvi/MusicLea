package com.musiclea.app.domain.engine

/**
 * Why an attempt failed, in the words the app shows.
 *
 * The code is what the rest of the app reasons about: a session problem is answered with a
 * session, a network problem is answered with a retry, and a source that simply refuses stays a
 * plain failure. The sentence is the only part the user ever reads, so it never carries the
 * engine's own text.
 */
enum class DownloadErrorCode(val message: String) {
    INVALID_URL("That link does not look valid."),
    UNSUPPORTED_SITE("That platform or link is not supported."),
    EXTRACTION_FAILED("The information about the content could not be read."),
    LOGIN_REQUIRED("This content needs an authorized session."),
    AUTH_REQUIRED("This content needs an authorized session."),
    AUTH_NOT_SUPPORTED("There is no supported authentication method for this platform."),
    AUTH_INVALID("The configured session is not valid."),
    AUTH_EXPIRED("The session has expired; renew it or import your credentials again."),
    AUTH_CANCELED("The authentication was canceled."),
    OAUTH_FAILED("The platform authorization could not be completed."),
    OAUTH_REVOKED("The account authorization was revoked."),
    PRIVATE_OR_UNAVAILABLE("The content is private, unavailable or cannot be accessed."),
    FORMAT_UNAVAILABLE("The selected quality or format is no longer available."),
    NETWORK_ERROR("Check your connection and try again."),
    STORAGE_PERMISSION("The file could not be saved in the selected folder."),
    INSUFFICIENT_SPACE("There is not enough space available."),
    FFMPEG_FAILED("The file could not be processed or combined."),
    CANCELED("Download canceled."),
    ENGINE_OUTDATED("The engine needs to be updated."),
    ;

    /**
     * Whether the failure is about the session and not about the content itself.
     *
     * These are the codes a session can answer: the app says what is missing instead of showing
     * a dead end. A private or unavailable video is not one of them, because no session of the
     * user's own makes it public.
     */
    val needsSession: Boolean
        get() = this == LOGIN_REQUIRED ||
            this == AUTH_REQUIRED ||
            this == AUTH_INVALID ||
            this == AUTH_EXPIRED ||
            this == AUTH_NOT_SUPPORTED
}
