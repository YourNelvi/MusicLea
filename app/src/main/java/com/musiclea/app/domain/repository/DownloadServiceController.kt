package com.musiclea.app.domain.repository

/**
 * Notifies the Android foreground service when downloads are active in the background.
 */
interface DownloadServiceController {
    /** Ensures the foreground service is running and displays [activeCount] / [progress]. */
    fun update(activeCount: Int, title: String?, progress: Float?)

    /** Stops the foreground service when no downloads remain in flight. */
    fun stop()

    data object Noop : DownloadServiceController {
        override fun update(activeCount: Int, title: String?, progress: Float?) = Unit
        override fun stop() = Unit
    }
}
