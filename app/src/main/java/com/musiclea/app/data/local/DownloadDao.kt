package com.musiclea.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.musiclea.app.domain.model.DownloadState
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    abstract fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    abstract suspend fun findById(id: String): DownloadEntity?

    @Query("SELECT COUNT(*) FROM downloads WHERE state = :state")
    abstract suspend fun countByState(state: DownloadState): Int

    @Query("SELECT COUNT(*) FROM downloads WHERE sourceUrl = :url AND state IN (:states)")
    abstract suspend fun countActiveForUrl(url: String, states: List<DownloadState>): Int

    @Upsert
    abstract suspend fun upsert(download: DownloadEntity)

    @Query("UPDATE downloads SET state = :state, bytesWritten = :bytesWritten WHERE id = :id")
    abstract suspend fun updateProgress(id: String, state: DownloadState, bytesWritten: Long)

    @Query(
        "UPDATE downloads SET state = :state, destinationUri = :destinationUri, " +
            "bytesWritten = :bytesWritten, errorMessage = NULL WHERE id = :id",
    )
    abstract suspend fun updateCompleted(
        id: String,
        state: DownloadState,
        destinationUri: String,
        bytesWritten: Long,
    )

    @Query("UPDATE downloads SET state = :state, errorMessage = :errorMessage WHERE id = :id")
    abstract suspend fun updateFailed(id: String, state: DownloadState, errorMessage: String)

    @Query(
        "UPDATE downloads SET state = :state, errorMessage = :errorMessage " +
            "WHERE state IN (:fromStates)",
    )
    abstract suspend fun failAllInStates(
        fromStates: List<DownloadState>,
        state: DownloadState,
        errorMessage: String,
    ): Int

    @Query(
        "UPDATE downloads SET state = :state, errorMessage = :errorMessage " +
            "WHERE id = :id AND state IN (:fromStates)",
    )
    abstract suspend fun failInStates(
        id: String,
        fromStates: List<DownloadState>,
        state: DownloadState,
        errorMessage: String,
    ): Int
}
