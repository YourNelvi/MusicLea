package com.musiclea.app.data.library

import com.musiclea.app.data.local.TrackDao
import com.musiclea.app.data.local.TrackEntity
import com.musiclea.app.data.local.VideoDao
import com.musiclea.app.data.local.VideoEntity
import com.musiclea.app.domain.model.Track
import com.musiclea.app.domain.model.Video
import com.musiclea.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OfflineLibraryRepository(
    private val trackDao: TrackDao,
    private val videoDao: VideoDao,
    private val scanner: LibraryScanner,
) : LibraryRepository {

    override fun observeTracks(): Flow<List<Track>> =
        trackDao.observeAll().map { entities -> entities.map(TrackEntity::toDomain) }

    override fun observeVideos(): Flow<List<Video>> =
        videoDao.observeAll().map { entities -> entities.map(VideoEntity::toDomain) }

    override suspend fun refresh(audio: Boolean, video: Boolean) {
        // Both collections are read before either table is touched, so a scan that fails midway
        // leaves the stored library exactly as it was.
        val tracks = if (audio) scanner.scanAudio() else null
        val videos = if (video) scanner.scanVideos() else null
        tracks?.let { trackDao.replaceAll(it) }
        videos?.let { videoDao.replaceAll(it) }
    }

    override suspend fun removeTrack(id: Long) {
        trackDao.deleteById(id)
    }

    override suspend fun removeVideo(id: Long) {
        videoDao.deleteById(id)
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
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
    dateModifiedMs = dateModifiedMs,
    folder = folder,
)

internal fun VideoEntity.toDomain(): Video = Video(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    width = width,
    height = height,
    uri = uri,
    sizeBytes = sizeBytes,
    dateAddedMs = dateAddedMs,
)
