package com.musiclea.app.domain.repository

/**
 * A download that is ready to start except for one answer: what to do with the copy of the same
 * song that is already in the collection.
 *
 * It lives in memory only. A question that survived a restart would ask the user about a decision
 * the next process already took when it recovered the interrupted attempt.
 *
 * @property id the queued attempt waiting for the answer.
 * @property title the song both copies are of, for the question itself.
 */
data class DuplicateDecision(
    val id: String,
    val title: String,
)

/** What the user chose for a download whose song is already in the collection. */
enum class DuplicateResolution {
    /** Downloads again and removes the copy that was there. */
    REPLACE,

    /** Downloads again and leaves the existing copy in place. */
    KEEP_BOTH,

    /** Stops the attempt because the user backed out. */
    CANCEL,

    /** Stops the attempt because the configured policy never wanted a second copy. */
    SKIP,
}
