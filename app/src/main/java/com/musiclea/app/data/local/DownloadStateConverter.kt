package com.musiclea.app.data.local

import androidx.room.TypeConverter
import com.musiclea.app.domain.model.DownloadState

/**
 * Stores [DownloadState] as its own name.
 *
 * An unknown name resolves to [DownloadState.QUEUED] instead of throwing: a row written by a
 * newer build must stay readable by an older one, and a queued attempt is the state that can be
 * safely resumed or retried.
 *
 * The name `RUNNING` is the one this app used before the states were split apart. A row that
 * still carries it was downloading when it was written, so it is read as [DownloadState.DOWNLOADING]
 * instead of falling back to a queued attempt that never started.
 */
class DownloadStateConverter {

    @TypeConverter
    fun fromState(state: DownloadState): String = state.name

    @TypeConverter
    fun toState(value: String): DownloadState = when (value) {
        LEGACY_RUNNING -> DownloadState.DOWNLOADING
        else -> runCatching { DownloadState.valueOf(value) }.getOrDefault(DownloadState.QUEUED)
    }

    private companion object {
        /** The name the running state had before the states were split apart. */
        const val LEGACY_RUNNING = "RUNNING"
    }
}
