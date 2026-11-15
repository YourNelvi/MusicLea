package com.musiclea.app.domain.model

/**
 * The life of a single download attempt.
 *
 * The state is stored as its own name, so the persisted value stays readable and a new state can
 * be added without rewriting the rows that already exist.
 */
enum class DownloadState {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
}
