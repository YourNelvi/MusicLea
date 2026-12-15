package com.musiclea.app.domain.engine

/**
 * A download that did not work, described in words the user can read.
 *
 * The engine's own error text is kept as the cause, but the message is the short version shown
 * in the interface. [code] is the reason behind that sentence, and [detail] is the engine's own
 * line kept apart for a technical reading; neither of them replaces the message.
 */
class DownloadEngineException(
    message: String,
    cause: Throwable? = null,
    val code: DownloadErrorCode? = null,
    val detail: String? = null,
) : Exception(message, cause)
