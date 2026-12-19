package com.musiclea.app.data.local

import androidx.room.ColumnInfo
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
    /**
     * Size of the file in bytes, or zero when the device does not report one.
     *
     * The column starts at zero for rows scanned before it existed; the next scan fills it, and
     * zero means "not measured" instead of a real empty file.
     */
    @ColumnInfo(defaultValue = "0")
    val sizeBytes: Long = 0L,
    /**
     * When the device added the file to its collection, in epoch milliseconds, or zero when the
     * device did not say. The column starts at zero for rows scanned before it existed.
     */
    @ColumnInfo(defaultValue = "0")
    val dateAddedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0")
    val dateModifiedMs: Long = 0L,
    val folder: String? = null,
)
