package com.musiclea.app.domain.session

import com.musiclea.app.domain.engine.CookieStoreStatus

/**
 * What the app knows about one service's session.
 *
 * The method and the status travel together because they answer different questions: the method
 * says how the service is reached, the status says how that method is doing.
 */
data class SessionState(
    val method: AuthMethod,
    val status: AuthStatus,
)

/**
 * Reads the session of a service from its cookie store.
 *
 * A jar that is there and can be read is a connected cookie session: the platform has not
 * refused it yet, and a request that does will move it to expired. A jar that cannot be read is
 * an invalid session and not a missing one, because the file is there, it just cannot be used.
 */
fun sessionStateFor(store: CookieStoreStatus): SessionState = when {
    !store.exists -> SessionState(AuthMethod.NONE, AuthStatus.NOT_CONFIGURED)
    store.formatValid == false -> SessionState(AuthMethod.COOKIES, AuthStatus.INVALID)
    else -> SessionState(AuthMethod.COOKIES, AuthStatus.CONNECTED)
}
