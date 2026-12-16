package com.musiclea.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    abstract fun observeAll(): Flow<List<TrackEntity>>

    @Upsert
    abstract suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks")
    abstract suspend fun deleteAll()

    @Query("DELETE FROM tracks WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    /**
     * Replaces the stored library with [tracks] in one transaction.
     *
     * The library mirrors the device, so a track that disappeared between scans must disappear
     * here too; deleting and re-inserting as separate statements would expose a half-empty
     * library to any observer reading in between.
     */
    @Transaction
    open suspend fun replaceAll(tracks: List<TrackEntity>) {
        deleteAll()
        upsertAll(tracks)
    }
}
