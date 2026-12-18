package com.musiclea.app.ui.library

/**
 * The address MediaStore gives to the cover art of one album, or null when the scan saw no album.
 */
internal fun albumArtUrl(albumId: Long?): String? =
    albumId?.let { "content://media/external/audio/albumart/$it" }
