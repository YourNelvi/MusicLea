package com.musiclea.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One video as the device reports it. */
@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    /** Frame width in pixels; null when the device does not report one. */
    val width: Int? = null,
    /** Frame height in pixels; null when the device does not report one. */
    val height: Int? = null,
    val uri: String,
)
