package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackEntity

/**
 * Reads the audio that exists on the device.
 */
fun interface LibraryScanner {
    suspend fun scan(): List<TrackEntity>
}
