package com.musiclea.app.domain.engine

/**
 * A download that did not work, described in words the user can read.
 *
 * The engine's own error text is kept as the cause, but the message is the short version shown
 * in the interface.
 */
class DownloadEngineException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
