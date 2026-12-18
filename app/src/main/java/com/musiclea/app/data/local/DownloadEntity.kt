package com.musiclea.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.DownloadState

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val sourceId: String?,
    val title: String,
    val artist: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
    val state: DownloadState,
    val bytesWritten: Long,
    val destinationUri: String?,
    val errorMessage: String?,
    /** What the app could not verify about a finished file, when something was missing. */
    val warning: String? = null,
    /**
     * Which kind of media this attempt produces.
     *
     * The column starts as audio: every attempt made before this column existed downloaded
     * sound, and the default keeps those rows readable without a rewrite.
     */
    @ColumnInfo(defaultValue = "AUDIO")
    val outputType: OutputType = OutputType.AUDIO,
    /**
     * How the file was produced, as a short label (`M4A · 128 kbps`, `720p · MP4`).
     *
     * The column starts empty: nothing was recorded about the quality before this version, and
     * an attempt that says nothing is better than one that names a quality it never had.
     */
    val qualityLabel: String? = null,
    val createdAt: Long,
)
