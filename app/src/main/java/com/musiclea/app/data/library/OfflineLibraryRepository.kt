package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackDao
import com.musiclea.app.data.local.TrackEntity
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OfflineLibraryRepository(
    private val trackDao: TrackDao,
    private val scanner: LibraryScanner,
) : LibraryRepository {

    override fun observeTracks(): Flow<List<Track>> =
        trackDao.observeAll().map { entities -> entities.map(TrackEntity::toDomain) }

    override suspend fun refresh() {
        trackDao.replaceAll(scanner.scan())
    }
}

internal fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = uri,
    albumId = albumId,
)
