package com.musiclea.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The two places the floating dock offers, in dock order.
 *
 * The order is the order of the work: paste a link, then watch and manage your downloads.
 * Settings is reached from the screen that starts a download, so it stays a route of its own.
 */
enum class MusicLeaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Home(route = "home", label = "Inicio", icon = Icons.Filled.Home),
    Downloads(route = "downloads", label = "Descargas", icon = MusicLeaIcons.Download),
    Lyrics(route = "lyrics", label = "Letras", icon = MusicLeaIcons.Lyrics),
}

/** The route Settings is pushed onto, outside the bar. */
internal const val SETTINGS_ROUTE = "settings"
