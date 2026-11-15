package com.musiclea.app.di

import java.io.File

/**
 * The folder where downloads are written before they reach the shared music collection.
 *
 * It lives in the app's own storage, so a download that never finishes leaves nothing behind in
 * the user's music.
 */
class DownloadRoot(
    val directory: File,
)
