package com.musiclea.app.domain.publish

/**
 * A file the shared music collection refused.
 */
class MediaPublishException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
