package com.musiclea.app.data.download

import com.musiclea.app.data.local.DownloadDao
import com.musiclea.app.data.local.DownloadEntity
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.model.DownloadState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A download table held in memory.
 *
 * Rows are merged by their primary key on every write, so a missing update cannot hide behind a
 * duplicated row.
 */
class FakeDownloadDao : DownloadDao() {

    private val rows = LinkedHashMap<String, DownloadEntity>()
    private val published = MutableStateFlow<List<DownloadEntity>>(emptyList())

    override fun observeAll(): Flow<List<DownloadEntity>> = published

    override suspend fun findById(id: String): DownloadEntity? = rows[id]

    override suspend fun countByState(state: DownloadState): Int =
        rows.values.count { it.state == state }

    override suspend fun countActiveForUrl(url: String, states: List<DownloadState>): Int =
        rows.values.count { it.sourceUrl == url && it.state in states }

    override suspend fun completedMatching(
        sourceId: String?,
        title: String,
        artist: String?,
        state: DownloadState,
        outputType: OutputType,
    ): List<DownloadEntity> = rows.values.filter { row ->
        row.state == state &&
            row.outputType == outputType &&
            (row.sourceId == sourceId ||
                (row.title == title && row.artist.orEmpty() == artist.orEmpty()))
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
        publish()
    }

    override suspend fun deleteByStates(states: List<DownloadState>) {
        rows.entries.removeAll { it.value.state in states }
        publish()
    }

    override suspend fun upsert(download: DownloadEntity) {
        rows[download.id] = download
        publish()
    }

    override suspend fun updateProgress(id: String, state: DownloadState, bytesWritten: Long) {
        val row = rows[id] ?: return
        rows[id] = row.copy(state = state, bytesWritten = bytesWritten)
        publish()
    }

    override suspend fun updateQualityLabel(id: String, qualityLabel: String) {
        val row = rows[id] ?: return
        rows[id] = row.copy(qualityLabel = qualityLabel)
        publish()
    }

    /** Blocks the completion write until it is released, so the window right after a publish can be observed. */
    var completeGate: CompletableDeferred<Unit>? = null

    override suspend fun updateCompleted(
        id: String,
        state: DownloadState,
        destinationUri: String,
        bytesWritten: Long,
        warning: String?,
    ) {
        completeGate?.await()
        val row = rows[id] ?: return
        rows[id] = row.copy(
            state = state,
            destinationUri = destinationUri,
            bytesWritten = bytesWritten,
            errorMessage = null,
            warning = warning,
        )
        publish()
    }

    override suspend fun updateFailed(id: String, state: DownloadState, errorMessage: String) {
        val row = rows[id] ?: return
        rows[id] = row.copy(state = state, errorMessage = errorMessage)
        publish()
    }

    override suspend fun failAllInStates(
        fromStates: List<DownloadState>,
        state: DownloadState,
        errorMessage: String,
    ): Int {
        var changed = 0
        for ((id, row) in rows.toList()) {
            if (row.state in fromStates) {
                rows[id] = row.copy(state = state, errorMessage = errorMessage)
                changed++
            }
        }
        if (changed > 0) publish()
        return changed
    }

    override suspend fun failInStates(
        id: String,
        fromStates: List<DownloadState>,
        state: DownloadState,
        errorMessage: String,
    ): Int {
        val row = rows[id] ?: return 0
        if (row.state !in fromStates) return 0
        rows[id] = row.copy(state = state, errorMessage = errorMessage)
        publish()
        return 1
    }

    /** The rows as they stand, for assertions. */
    fun snapshot(): List<DownloadEntity> = rows.values.toList()

    private fun publish() {
        published.value = rows.values.toList()
    }
}
