package com.musiclea.app.data.local

import androidx.room.TypeConverter
import com.musiclea.app.domain.model.DownloadState

/**
 * Stores [DownloadState] as its own name.
 *
 * An unknown name resolves to [DownloadState.QUEUED] instead of throwing: a row written by a
 * newer build must stay readable by an older one, and a queued attempt is the state that can be
 * safely resumed or retried.
 */
class DownloadStateConverter {

    @TypeConverter
    fun fromState(state: DownloadState): String = state.name

    @TypeConverter
    fun toState(value: String): DownloadState =
        runCatching { DownloadState.valueOf(value) }.getOrDefault(DownloadState.QUEUED)
}
