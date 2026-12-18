package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackEntity
import com.musiclea.app.data.local.VideoEntity

/**
 * Reads the media that exists on the device, one collection at a time.
 *
 * The two collections are asked for separately because they are two different permissions: a
 * user may let the app read the music and not the videos, and the scan must still work.
 */
interface LibraryScanner {
    suspend fun scanAudio(): List<TrackEntity>

    suspend fun scanVideos(): List<VideoEntity>
}
