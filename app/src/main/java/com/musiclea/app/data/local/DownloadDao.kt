package com.musiclea.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.musiclea.app.domain.engine.OutputType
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

    /**
     * The finished downloads of the same song, in the same medium.
     *
     * Two attempts are the same song when the source gave them the same id, or, when an id cannot
     * be compared, when the title and the artist match. The artist is compared null-safely
     * because an unknown artist is not a different artist.
     *
     * The medium is part of the question: the video of a song is not a second copy of the song,
     * so a video never asks about the audio already in the collection.
     */
    @Query(
        "SELECT * FROM downloads WHERE state = :state AND outputType = :outputType AND (" +
            "sourceId = :sourceId OR " +
            "(title = :title AND COALESCE(artist, '') = COALESCE(:artist, '')))",
    )
    abstract suspend fun completedMatching(
        sourceId: String?,
        title: String,
        artist: String?,
        state: DownloadState,
        outputType: OutputType,
    ): List<DownloadEntity>

    @Query("DELETE FROM downloads WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("DELETE FROM downloads WHERE state IN (:states)")
    abstract suspend fun deleteByStates(states: List<DownloadState>)

    @Upsert
    abstract suspend fun upsert(download: DownloadEntity)

    @Query("UPDATE downloads SET state = :state, bytesWritten = :bytesWritten WHERE id = :id")
    abstract suspend fun updateProgress(id: String, state: DownloadState, bytesWritten: Long)

    @Query("UPDATE downloads SET qualityLabel = :qualityLabel WHERE id = :id")
    abstract suspend fun updateQualityLabel(id: String, qualityLabel: String)

    @Query(
        "UPDATE downloads SET state = :state, destinationUri = :destinationUri, " +
            "bytesWritten = :bytesWritten, errorMessage = NULL, warning = :warning " +
            "WHERE id = :id",
    )
    abstract suspend fun updateCompleted(
        id: String,
        state: DownloadState,
        destinationUri: String,
        bytesWritten: Long,
        warning: String?,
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
