package com.musiclea.app.domain.model

/**
 * The life of a single download attempt.
 *
 * The states are the ones the specification names: the attempt waits, reads the link, brings the
 * file down, finishes it, or it ends. A cancelled attempt is kept apart from a failed one: the
 * user stopped it, so nothing went wrong.
 *
 * The state is stored as its own name, so the persisted value stays readable and a new state can
 * be added without rewriting the rows that already exist.
 */
enum class DownloadState {
    /** The attempt is waiting for its turn, or for the user to answer a question about it. */
    QUEUED,

    /** The source is being asked what the link points at. */
    INSPECTING,

    /** The file is coming down. */
    DOWNLOADING,

    /** The file is there and the app is finishing it: cover, metadata and delivery. */
    POST_PROCESSING,

    /** The file is in the collection. */
    COMPLETED,

    /** The attempt could not finish. */
    FAILED,

    /** The user stopped the attempt. */
    CANCELED,
}
