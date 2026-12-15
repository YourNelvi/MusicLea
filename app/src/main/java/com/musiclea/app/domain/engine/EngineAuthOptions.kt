package com.musiclea.app.domain.engine

import java.io.File

/**
 * The session one engine request may use.
 *
 * The only thing that crosses into the engine is the path of the cookie jar of the service the
 * link belongs to. There is no field for a token on purpose: an OAuth token is never handed to
 * yt-dlp, because the engine cannot use it and the platform did not authorize it for that.
 */
data class EngineAuthOptions(val cookieFile: File?) {

    /** Whether this request carries a session at all. */
    val hasSession: Boolean
        get() = cookieFile != null
}
