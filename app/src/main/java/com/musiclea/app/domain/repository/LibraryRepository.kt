package com.musiclea.app.domain.repository

import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    /** Emits the current audio library whenever it changes. */
    fun observeTracks(): Flow<List<Track>>

    /** Emits the current video library whenever it changes. */
    fun observeVideos(): Flow<List<Video>>

    /**
     * Re-reads the device library and replaces the stored contents with what it found.
     *
     * The two collections are read on their own: reading only the audio the app holds permission
     * for must not wipe the videos it could not read this time.
     */
    suspend fun refresh(audio: Boolean, video: Boolean)

    /**
     * Forgets a track once the device confirmed its file was deleted.
     *
     * The row mirrors the device collection, so a file the user removed must leave the library
     * here as well instead of waiting for the next scan.
     */
    suspend fun removeTrack(id: Long)

    /** Forgets a video once the device confirmed its file was deleted. */
    suspend fun removeVideo(id: Long)
}
