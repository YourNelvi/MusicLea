package com.musiclea.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.musiclea.app.ui.MusicLeaApp
import com.musiclea.app.ui.theme.MusicLeaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Dark Studio Glass is the identity, not a preference: the backdrop, the glass fills and
            // the accents are the same obsidian room on every device archive. Following the system
            // light mode here painted a light palette over that fixed dark room, so titles went
            // black on black. The room does not switch rooms.
            MusicLeaTheme(darkTheme = true) {
                MusicLeaApp()
            }
        }
    }
}
