package com.musiclea.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class MusicLeaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(route = "home", label = "Home", icon = Icons.Filled.Home),
    Library(route = "library", label = "Library", icon = Icons.AutoMirrored.Filled.List),
    Queue(route = "queue", label = "Queue", icon = Icons.Filled.PlayArrow),
    Settings(route = "settings", label = "Settings", icon = Icons.Filled.Settings),
}
