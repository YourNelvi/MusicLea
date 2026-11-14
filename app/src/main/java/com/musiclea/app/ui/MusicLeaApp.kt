package com.musiclea.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musiclea.app.ui.downloads.DownloadsScreen
import com.musiclea.app.ui.home.HomeScreen
import com.musiclea.app.ui.library.LibraryRoute
import com.musiclea.app.ui.navigation.MusicLeaDestination
import com.musiclea.app.ui.settings.SettingsScreen

@Composable
fun MusicLeaApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                MusicLeaDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = { navController.navigateToTab(destination) },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MusicLeaDestination.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(MusicLeaDestination.Home.route) { HomeScreen() }
            composable(MusicLeaDestination.Library.route) { LibraryRoute() }
            composable(MusicLeaDestination.Downloads.route) { DownloadsScreen() }
            composable(MusicLeaDestination.Settings.route) { SettingsScreen() }
        }
    }
}

private fun NavHostController.navigateToTab(destination: MusicLeaDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
