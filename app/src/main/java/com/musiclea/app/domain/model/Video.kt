package com.musiclea.app.domain.model

/**
 * A video stored on the device, independent of where it came from.
 *
 * @property id stable identifier, unique within the video collection.
 * @property durationMs length in milliseconds; zero when the device does not know it.
 * @property width frame width in pixels, or null when the device does not report one.
 * @property height frame height in pixels, or null when the device does not report one.
 * @property uri location the player resolves: a content:// or file:// URI.
 * @property sizeBytes size of the file in bytes, or zero when the device does not report one.
 * @property dateAddedMs when the device added the file to its collection, in epoch milliseconds,
 *   or zero when the device did not say.
 */
data class Video(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val width: Int? = null,
    val height: Int? = null,
    val uri: String,
    val sizeBytes: Long = 0L,
    val dateAddedMs: Long = 0L,
)
