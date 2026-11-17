package com.musiclea.app.data.library

import android.content.ContentResolver
import android.database.Cursor
import android.provider.MediaStore
import com.musiclea.app.data.local.TrackEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the device music library from MediaStore.
 */
class MediaStoreLibraryScanner(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LibraryScanner {

    override suspend fun scan(): List<TrackEntity> = withContext(ioDispatcher) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        )

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use(Cursor::readRows) ?: error("MediaStore returned no cursor for the audio library")
    }
}

private fun Cursor.readRows(): List<TrackEntity> {
    val idIndex = getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
    val titleIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
    val artistIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
    val albumIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
    val durationIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
    val albumIdIndex = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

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
                ).toTrackEntity(),
            )
        }
    }
}
