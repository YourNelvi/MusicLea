package com.musiclea.app.data.library

import android.content.ContentResolver
import android.database.Cursor
import android.provider.MediaStore
import com.musiclea.app.data.local.TrackEntity
import com.musiclea.app.data.local.VideoEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the device audio and video libraries from MediaStore.
 */
class MediaStoreLibraryScanner(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LibraryScanner {

    override suspend fun scanAudio(): List<TrackEntity> = withContext(ioDispatcher) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.RELATIVE_PATH,
        )

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use(Cursor::readRows) ?: error("MediaStore returned no cursor for the audio library")
    }

    override suspend fun scanVideos(): List<VideoEntity> = withContext(ioDispatcher) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.ARTIST,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
        )

        contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Video.Media.IS_PENDING} = 0",
            null,
            "${MediaStore.Video.Media.TITLE} COLLATE NOCASE ASC",
        )?.use(Cursor::readVideoRows) ?: error("MediaStore returned no cursor for the video library")
    }
}

private fun Cursor.readRows(): List<TrackEntity> {
    val idIndex = getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
    val titleIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
    val artistIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
    val albumIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
    val durationIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
    val albumIdIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
    val sizeIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
    val dateAddedIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
    val dateModifiedIndex = getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
    val relativePathIndex = getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)

    return buildList {
        while (moveToNext()) {
            add(
                MediaRow(
                    id = getLong(idIndex),
                    title = getString(titleIndex),
                    artist = getString(artistIndex),
                    album = getString(albumIndex),
                    durationMs = getLong(durationIndex),
                    albumId = getLong(albumIdIndex),
                    sizeBytes = getLong(sizeIndex),
                    dateAddedSeconds = getLong(dateAddedIndex),
                    dateModifiedSeconds = if (dateModifiedIndex >= 0) getLong(dateModifiedIndex) else 0L,
                    relativePath = if (relativePathIndex >= 0) getString(relativePathIndex) else null,
                ).toTrackEntity(),
            )
        }
    }
}

private fun Cursor.readVideoRows(): List<VideoEntity> {
    val idIndex = getColumnIndexOrThrow(MediaStore.Video.Media._ID)
    val titleIndex = getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
    val artistIndex = getColumnIndexOrThrow(MediaStore.Video.Media.ARTIST)
    val durationIndex = getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
    val widthIndex = getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
    val heightIndex = getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
    val sizeIndex = getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
    val dateAddedIndex = getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

    return buildList {
        while (moveToNext()) {
            add(
                VideoRow(
                    id = getLong(idIndex),
                    title = getString(titleIndex),
                    artist = getString(artistIndex),
                    durationMs = getLong(durationIndex),
                    width = getInt(widthIndex),
                    height = getInt(heightIndex),
                    sizeBytes = getLong(sizeIndex),
                    dateAddedSeconds = getLong(dateAddedIndex),
                ).toVideoEntity(),
            )
        }
    }
}
