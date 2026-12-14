package com.musiclea.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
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
    val createdAt: Long,
)
