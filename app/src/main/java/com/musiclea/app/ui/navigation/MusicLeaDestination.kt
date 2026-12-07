package com.musiclea.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The three places the floating dock offers, in dock order.
 *
 * The order is the order of the work: paste a link, watch it come down, then find it in the
 * collection. The dock is for where the user goes next, not for every screen the app has, and
 * Settings is reached from the screen that starts a download, so it stays a route of its own.
 */
enum class MusicLeaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(route = "home", label = "Home", icon = Icons.Filled.Home),
    Downloads(route = "downloads", label = "Downloads", icon = MusicLeaIcons.Download),
    Library(route = "library", label = "Library", icon = Icons.AutoMirrored.Filled.List),
}

/** The route Settings is pushed onto, outside the bar. */
internal const val SETTINGS_ROUTE = "settings"
