package com.musiclea.app.domain.session

/**
 * What is known about the session of one service.
 *
 * The status says what the app knows, not what the platform thinks: an imported jar is a
 * connected session until a request proves the opposite.
 */
enum class AuthStatus {
    /** No session is configured for the service. */
    NOT_CONFIGURED,

    /** A session is configured and the platform has not refused it yet. */
    CONNECTED,

    /** The platform refused the session as expired. */
    EXPIRED,

    /** The session cannot be used. */
    INVALID,

    /** The service offers no method the app may use. */
    UNSUPPORTED,
}
