package com.musiclea.app.data.local

import androidx.room.ColumnInfo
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
    /** Size of the file in bytes, or zero when the device does not report one. */
    @ColumnInfo(defaultValue = "0")
    val sizeBytes: Long = 0L,
    /** When the device added the file to its collection, in epoch milliseconds, or zero. */
    @ColumnInfo(defaultValue = "0")
    val dateAddedMs: Long = 0L,
)
