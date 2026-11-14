package com.musiclea.app.domain.repository

import com.musiclea.app.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    /** Emits the current library contents whenever they change. */
    fun observeTracks(): Flow<List<Track>>

    /** Re-reads the device library and replaces the stored contents with what it found. */
    suspend fun refresh()
}
