package com.musiclea.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musiclea.app.ui.downloads.DownloadsRoute
import com.musiclea.app.ui.home.HomeRoute
import com.musiclea.app.ui.library.LibraryRoute
import com.musiclea.app.ui.navigation.MusicLeaDestination
import com.musiclea.app.ui.navigation.SETTINGS_ROUTE
import com.musiclea.app.ui.settings.SettingsRoute
import org.koin.androidx.compose.koinViewModel

/**
 * The shell: three places to go, and a bar that says whether anything is still coming down.
 *
 * Settings is not one of the three. It is pushed over the screen that starts a download, and while
 * it is open the bar steps out of the way so the page is read as a page and not as a tab.
 */
@Composable
fun MusicLeaApp(
    modifier: Modifier = Modifier,
    viewModel: AppViewModel = koinViewModel(),
) {
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (currentRoute != SETTINGS_ROUTE) {
                NavigationBar {
                    MusicLeaDestination.entries.forEach { destination ->
                        val running = destination == MusicLeaDestination.Downloads &&
                            activeDownloads > 0

                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = { navController.navigateToTab(destination) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (running) {
                                            Badge()
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = null,
                                    )
                                }
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MusicLeaDestination.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(MusicLeaDestination.Home.route) {
                HomeRoute(
                    onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                )
            }
            composable(MusicLeaDestination.Library.route) { LibraryRoute() }
            composable(MusicLeaDestination.Downloads.route) { DownloadsRoute() }
            composable(SETTINGS_ROUTE) {
                SettingsRoute(onBack = { navController.popBackStack() })
            }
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
