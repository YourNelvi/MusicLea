package com.musiclea.app.domain.media

import java.io.File

/**
 * Reads whether a finished file carries the picture the user asked for.
 *
 * The engine embeds the cover as part of its own work, so the only honest check is to open the
 * produced file and look. The port keeps that check out of the download flow: the file system and
 * the platform's media reader are details of one implementation, not of the decision.
 */
interface CoverInspector {

    /** True when [file] carries an embedded picture. */
    suspend fun hasEmbeddedCover(file: File): Boolean

    /** Returns the actual video resolution height in pixels, or null when unknown. */
    suspend fun videoHeight(file: File): Int? = null

    /** Returns the actual audio bitrate in kbps, or null when unknown. */
    suspend fun audioBitrateKbps(file: File): Int? = null
}
