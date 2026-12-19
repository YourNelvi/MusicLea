package com.musiclea.app.domain.repository

/**
 * Notifies the Android foreground service when downloads are active in the background.
 */
interface DownloadServiceController {
    /** Ensures the foreground service is running and displays [activeCount] / [progress]. */
    fun update(activeCount: Int, title: String?, progress: Float?)

    /** Ensures the foreground service is running with an explicit [statusText]. */
    fun updateState(
        activeCount: Int,
        title: String?,
        progress: Float?,
        statusText: String? = null,
    ) = update(activeCount, title, progress)

    /** Posts a user-visible notification when a download completes. */
    fun notifyCompleted(id: String, title: String, qualityLabel: String?) = Unit

    /** Posts a user-visible notification when a download fails. */
    fun notifyFailed(id: String, title: String, reason: String?) = Unit

    /** Stops the foreground service when no downloads remain in flight. */
    fun stop()

    data object Noop : DownloadServiceController {
        override fun update(activeCount: Int, title: String?, progress: Float?) = Unit
        override fun stop() = Unit
    }
}
