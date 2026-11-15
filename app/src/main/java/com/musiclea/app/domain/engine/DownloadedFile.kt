package com.musiclea.app.domain.engine

import java.io.File

/**
 * The audio file a download produced.
 *
 * @property file the file on disk.
 * @property extension the file extension, without the dot.
 * @property bytes size of the file.
 */
data class DownloadedFile(
    val file: File,
    val extension: String,
    val bytes: Long,
)
