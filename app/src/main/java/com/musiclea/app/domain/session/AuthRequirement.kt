package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.DownloadErrorCode

/**
 * What a piece of content asks for before it can be read.
 */
enum class AuthRequirement {
    /** The content is public: no session is needed and none is asked for. */
    PUBLIC_ACCESS,

    /** The content needs a session the user has not provided yet. */
    AUTHENTICATION_REQUIRED,

    /** A session may open the content, but the content is not closed to everyone. */
    AUTHENTICATION_OPTIONAL,

    /** No method the app may use opens the content. */
    AUTHENTICATION_UNSUPPORTED,
}

/**
 * Reads what a failure says about the content behind it.
 *
 * A failure that names the session is a content that needs one: the app says what is missing
 * instead of showing a dead end. A private or removed content is different, because a session
 * may open it or may not, and the app cannot promise either. A failure that is not about the
 * session leaves the content public, so the user keeps the public path.
 */
fun authRequirementFor(code: DownloadErrorCode): AuthRequirement = when (code) {
    DownloadErrorCode.LOGIN_REQUIRED,
    DownloadErrorCode.AUTH_REQUIRED,
    DownloadErrorCode.AUTH_INVALID,
    DownloadErrorCode.AUTH_EXPIRED,
    DownloadErrorCode.AUTH_CANCELED,
    DownloadErrorCode.OAUTH_FAILED,
    DownloadErrorCode.OAUTH_REVOKED -> AuthRequirement.AUTHENTICATION_REQUIRED
    DownloadErrorCode.PRIVATE_OR_UNAVAILABLE -> AuthRequirement.AUTHENTICATION_OPTIONAL
    DownloadErrorCode.AUTH_NOT_SUPPORTED -> AuthRequirement.AUTHENTICATION_UNSUPPORTED
    else -> AuthRequirement.PUBLIC_ACCESS
}
