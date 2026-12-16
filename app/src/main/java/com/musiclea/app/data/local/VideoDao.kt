package com.musiclea.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class VideoDao {
    @Query("SELECT * FROM videos ORDER BY title COLLATE NOCASE ASC")
    abstract fun observeAll(): Flow<List<VideoEntity>>

    @Upsert
    abstract suspend fun upsertAll(videos: List<VideoEntity>)

    @Query("DELETE FROM videos")
    abstract suspend fun deleteAll()

    @Query("DELETE FROM videos WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    /**
     * Replaces the stored video library with [videos] in one transaction.
     *
     * The library mirrors the device, so a video that disappeared between scans must disappear
     * here too; deleting and re-inserting as separate statements would expose a half-empty
     * library to any observer reading in between.
     */
    @Transaction
    open suspend fun replaceAll(videos: List<VideoEntity>) {
        deleteAll()
        upsertAll(videos)
    }
}
