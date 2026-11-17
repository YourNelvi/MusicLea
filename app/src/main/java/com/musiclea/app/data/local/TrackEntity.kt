package com.musiclea.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val uri: String,
    /** MediaStore's id for the album, which is how the device addresses its cover art. */
    val albumId: Long? = null,
)
