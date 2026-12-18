package com.musiclea.app.domain.session

/**
 * How a service is authenticated, when it is authenticated at all.
 */
enum class AuthMethod {
    /** No session: the request is anonymous. */
    NONE,

    /** A cookie jar the user imported for that one service. */
    COOKIES,

    /** An official account authorization. */
    OAUTH,
}
