package com.musiclea.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class MusicLeaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(route = "home", label = "Home", icon = Icons.Filled.Home),
    Library(route = "library", label = "Library", icon = Icons.AutoMirrored.Filled.List),
    Downloads(route = "downloads", label = "Downloads", icon = Icons.Filled.KeyboardArrowDown),
    Settings(route = "settings", label = "Settings", icon = Icons.Filled.Settings),
}
