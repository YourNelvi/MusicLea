package com.musiclea.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The places the bottom bar offers.
 *
 * Three, on purpose: the bar is for where the user goes next, not for every screen the app has.
 * Settings is reached from the screen that starts a download, so it is a route of its own rather
 * than a tab.
 */
enum class MusicLeaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(route = "home", label = "Home", icon = Icons.Filled.Home),
    Library(route = "library", label = "Library", icon = Icons.AutoMirrored.Filled.List),
    Downloads(route = "downloads", label = "Downloads", icon = MusicLeaIcons.Download),
}

/** The route Settings is pushed onto, outside the bar. */
internal const val SETTINGS_ROUTE = "settings"
