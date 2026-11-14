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
            MusicLeaTheme {
                MusicLeaApp()
            }
        }
    }
}
