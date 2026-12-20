package com.musiclea.app.domain.lyrics

import com.musiclea.app.domain.engine.LyricsMode
import java.io.File

/**
 * Lyrics returned for a track by a lyrics provider such as LRCLIB.
 */
data class LyricsResult(
    val trackName: String,
    val artistName: String?,
    val syncedLyrics: String?,
    val plainLyrics: String?,
    val id: Long? = null,
    val albumName: String? = null,
    val durationSec: Long? = null,
) {
    fun pick(mode: LyricsMode): String? = when (mode) {
        LyricsMode.SYNCED ->
            syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics?.takeIf { it.isNotBlank() }

        LyricsMode.PLAIN ->
            plainLyrics?.takeIf { it.isNotBlank() } ?: syncedLyrics?.takeIf { it.isNotBlank() }
    }
}

/** Fetches song lyrics for a track. */
interface LyricsProvider {
    suspend fun fetchLyrics(
        title: String,
        artist: String?,
        durationMs: Long,
    ): LyricsResult?

    suspend fun searchLyricsCandidates(
        title: String,
        artist: String?,
        durationMs: Long,
    ): List<LyricsResult> = listOfNotNull(fetchLyrics(title, artist, durationMs))
}

/** Result of embedding lyrics into a MediaStore URI. */
sealed interface EmbedOutcome {
    data object Success : EmbedOutcome
    data object NeedsWritePermission : EmbedOutcome
    data class Failed(val reason: String? = null) : EmbedOutcome
}

/** Embeds lyrics metadata into an audio file or a published MediaStore URI. */
interface LyricsEmbedder {
    suspend fun embedInFile(file: File, lyrics: String): Boolean
    suspend fun embedInContentUri(contentUri: String, fileExtensionHint: String, lyrics: String): Boolean
    suspend fun embedInContentUriWithOutcome(
        contentUri: String,
        fileExtensionHint: String,
        lyrics: String,
    ): EmbedOutcome = if (embedInContentUri(contentUri, fileExtensionHint, lyrics)) {
        EmbedOutcome.Success
    } else {
        EmbedOutcome.Failed()
    }

    suspend fun saveLrcFile(title: String, artist: String?, lyrics: String): Boolean = false
}
