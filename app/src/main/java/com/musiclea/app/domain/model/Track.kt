package com.musiclea.app.domain.model

/**
 * A playable track, independent of where it came from.
 *
 * @property id stable identifier, unique across the library.
 * @property uri location the player resolves: a content:// or file:// URI.
 * @property sizeBytes size of the file in bytes, or zero when the device does not report one.
 * @property dateAddedMs when the device added the file to its collection, in epoch milliseconds,
 *   or zero when the device did not say.
 */
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val uri: String,
    /** MediaStore's id for the album, which addresses its cover art on this device. */
    val albumId: Long? = null,
    val sizeBytes: Long = 0L,
    val dateAddedMs: Long = 0L,
    val dateModifiedMs: Long = 0L,
    val folder: String? = null,
)
