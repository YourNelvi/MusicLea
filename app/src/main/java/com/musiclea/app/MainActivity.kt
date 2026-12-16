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
import com.musiclea.app.ui.MusicLeaApp
import com.musiclea.app.ui.home.extractSharedLink
import com.musiclea.app.ui.theme.MusicLeaTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** The link another app shared with us, waiting for the home screen to ask about it. */
    private val sharedLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedLink.value = sharedLinkFrom(intent)
        // The room is always dark, so the system bars must always draw light icons. Letting
        // enableEdgeToEdge follow the system here produced dark icons on the obsidian backdrop
        // whenever the device itself was in light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val incoming by sharedLink.collectAsStateWithLifecycle()
            // Dark Studio Glass is the identity, not a preference: the backdrop, the glass fills and
            // the accents are the same obsidian room on every device archive. Following the system
            // light mode here painted a light palette over that fixed dark room, so titles went
            // black on black. The room does not switch rooms.
            MusicLeaTheme(darkTheme = true) {
                MusicLeaApp(
                    sharedLink = incoming,
                    onSharedLinkConsumed = { sharedLink.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedLink.value = sharedLinkFrom(intent)
    }

    /**
     * The link carried by the intent that opened the app.
     *
     * Only a text share is read, and only the link inside it is kept: the title and the words an
     * app adds around it are dropped. A share without an http link answers null.
     */
    private fun sharedLinkFrom(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_SEND ->
            if (intent.type == "text/plain") {
                extractSharedLink(intent.getStringExtra(Intent.EXTRA_TEXT))
            } else {
                null
            }
        else -> null
    }
}
