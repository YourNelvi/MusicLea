package com.musiclea.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.musiclea.app.data.engine.cleanArtist
import com.musiclea.app.data.engine.cleanTitle
import com.musiclea.app.data.lyrics.LrcLibClient
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext

/**
 * Handles Poweramp's `ACTION_NEED_LYRICS` plugin broadcast and replies with
 * `ACTION_UPDATE_LYRICS` from LRCLIB.
 */
class PowerampLyricsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != PowerampLyricsProtocol.ACTION_NEED_LYRICS) return

        val request = PowerampLyricsProtocol.parseRequest(intent) ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull()
                val provider: LyricsProvider = koin?.getOrNull() ?: LrcLibClient()
                val mode: LyricsMode = koin?.getOrNull<DownloadSettings>()?.current()?.lyricsMode
                    ?: LyricsMode.SYNCED

                val queryTitle = cleanTitle(request.title).ifBlank { request.title }
                val queryArtist = request.artist?.let { cleanArtist(it).ifBlank { it } }

                val result = withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
                    provider.fetchLyrics(
                        title = queryTitle,
                        artist = queryArtist,
                        durationMs = request.durationMs,
                    )
                }
                val lyricsText = result?.pick(mode)
                val response = PowerampLyricsProtocol.buildResponseIntent(
                    realId = request.realId,
                    lyrics = lyricsText,
                    infoLine = if (lyricsText != null) "SoundReel · LRCLIB" else null,
                )
                appContext.sendBroadcast(response)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        private const val LOOKUP_TIMEOUT_MS = 8_500L
    }
}

data class PowerampLyricsRequest(
    val realId: Long,
    val title: String,
    val artist: String?,
    val durationMs: Long,
)

object PowerampLyricsProtocol {
    const val POWERAMP_PACKAGE = "com.maxmpz.audioplayer"
    const val ACTION_NEED_LYRICS = "com.maxmpz.audioplayer.ACTION_NEED_LYRICS"
    const val ACTION_UPDATE_LYRICS = "com.maxmpz.audioplayer.ACTION_UPDATE_LYRICS"
    const val ACTION_LYRICS_LINK = "com.maxmpz.audioplayer.ACTION_LYRICS_LINK"

    const val EXTRA_REAL_ID = "realId"
    const val EXTRA_TITLE = "title"
    const val EXTRA_ARTIST = "artist"
    const val EXTRA_DURATION = "dur"
    const val EXTRA_TRACK = "track"

    const val EXTRA_ID = "id"
    const val EXTRA_LYRICS = "lyrics"
    const val EXTRA_INFO_LINE = "info_line"

    fun parseRequest(intent: Intent): PowerampLyricsRequest? {
        val realId = intent.getLongExtra(EXTRA_REAL_ID, 0L)
        val title = intent.getStringExtra(EXTRA_TITLE)?.trim().orEmpty()
        if (realId == 0L || title.isEmpty()) return null
        val artist = intent.getStringExtra(EXTRA_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
        val durationSec = intent.getIntExtra(EXTRA_DURATION, 0).coerceAtLeast(0)
        return PowerampLyricsRequest(
            realId = realId,
            title = title,
            artist = artist,
            durationMs = durationSec * 1_000L,
        )
    }

    fun parseLyricsLinkIntent(intent: Intent?): PowerampLyricsRequest? {
        if (intent?.action != ACTION_LYRICS_LINK) return null
        val trackBundle = intent.getBundleExtra(EXTRA_TRACK)
        val realId = trackBundle?.getLong(EXTRA_REAL_ID, 0L)
            ?: intent.getLongExtra(EXTRA_REAL_ID, 0L)
        val title = (trackBundle?.getString(EXTRA_TITLE) ?: intent.getStringExtra(EXTRA_TITLE))
            ?.trim()
            .orEmpty()
        if (title.isEmpty()) return null
        val artist = (trackBundle?.getString(EXTRA_ARTIST) ?: intent.getStringExtra(EXTRA_ARTIST))
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val durationSec = (trackBundle?.getInt(EXTRA_DURATION, 0) ?: intent.getIntExtra(EXTRA_DURATION, 0))
            .coerceAtLeast(0)
        return PowerampLyricsRequest(
            realId = realId,
            title = title,
            artist = artist,
            durationMs = durationSec * 1_000L,
        )
    }

    fun buildResponseIntent(
        realId: Long,
        lyrics: String?,
        infoLine: String? = null,
    ): Intent = Intent(ACTION_UPDATE_LYRICS).apply {
        setPackage(POWERAMP_PACKAGE)
        putExtra(EXTRA_ID, realId)
        putExtra(EXTRA_LYRICS, lyrics?.takeIf { it.isNotBlank() })
        if (!infoLine.isNullOrBlank()) {
            putExtra(EXTRA_INFO_LINE, infoLine)
        }
    }
}
