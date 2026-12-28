package com.musiclea.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.platform.PowerampLyricsProtocol
import com.musiclea.app.platform.PowerampLyricsRequest
import com.musiclea.app.ui.MusicLeaApp
import com.musiclea.app.ui.home.extractSharedLinkFromCandidates
import com.musiclea.app.ui.home.isTextShareMimeType
import com.musiclea.app.ui.theme.MusicLeaTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** The link another app shared with us, waiting for the home screen to ask about it. */
    private val sharedLink = MutableStateFlow<String?>(null)
    private val powerampTrack = MutableStateFlow<PowerampLyricsRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedLink.value = sharedLinkFrom(intent)
        powerampTrack.value = PowerampLyricsProtocol.parseLyricsLinkIntent(intent)
        // The room is always dark, so the system bars must always draw light icons. Letting
        // enableEdgeToEdge follow the system here produced dark icons on the obsidian backdrop
        // whenever the device itself was in light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val incoming by sharedLink.collectAsStateWithLifecycle()
            val incomingPoweramp by powerampTrack.collectAsStateWithLifecycle()
            // Dark Studio Glass is the identity, not a preference: the backdrop, the glass fills and
            // the accents are the same obsidian room on every device archive. Following the system
            // light mode here painted a light palette over that fixed dark room, so titles went
            // black on black. The room does not switch rooms.
            MusicLeaTheme(darkTheme = true) {
                MusicLeaApp(
                    sharedLink = incoming,
                    onSharedLinkConsumed = { sharedLink.value = null },
                    powerampTrack = incomingPoweramp,
                    onPowerampTrackConsumed = { powerampTrack.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedLink.value = sharedLinkFrom(intent)
        PowerampLyricsProtocol.parseLyricsLinkIntent(intent)?.let {
            powerampTrack.value = it
        }
    }

    /**
     * The link carried by the intent that opened the app.
     *
     * Social apps differ in how they attach a shared URL: plain text, HTML text, subject, or
     * clip data, and often include a charset parameter in the MIME type. Only an http(s) link is
     * kept; surrounding titles and words are dropped, and shares without a link answer null.
     */
    private fun sharedLinkFrom(intent: Intent?): String? {
        if (intent?.action == Intent.ACTION_VIEW) {
            // A link opened with "Open with": the address is the data, not text to dig through.
            return extractSharedLinkFromCandidates(listOf(intent.dataString))
        }
        if (intent?.action != Intent.ACTION_SEND) return null
        if (!isTextShareMimeType(intent.type)) return null

        val candidates = buildList<CharSequence?> {
            add(intent.getCharSequenceExtra(Intent.EXTRA_TEXT))
            add(intent.getStringExtra(Intent.EXTRA_HTML_TEXT))
            add(intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT))
            intent.clipData?.let { clip ->
                for (index in 0 until clip.itemCount) {
                    val item = clip.getItemAt(index)
                    add(item.text)
                    add(item.htmlText)
                    add(item.uri?.toString())
                }
            }
            add(intent.dataString)
        }
        return extractSharedLinkFromCandidates(candidates)
    }
}
