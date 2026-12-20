package com.musiclea.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musiclea.app.ui.components.GlassDock
import com.musiclea.app.ui.components.StudioBackdrop
import com.musiclea.app.ui.downloads.DownloadsRoute
import com.musiclea.app.ui.home.HomeRoute
import com.musiclea.app.ui.lyrics.LyricsRoute
import com.musiclea.app.ui.navigation.MusicLeaDestination
import com.musiclea.app.ui.navigation.SETTINGS_ROUTE
import com.musiclea.app.ui.settings.SettingsRoute
import com.musiclea.app.ui.update.InstallPermissionDialog
import com.musiclea.app.ui.update.UpdateDialog
import com.musiclea.app.ui.update.UpdateViewModel
import org.koin.androidx.compose.koinViewModel
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.musiclea.app.platform.MediaPermissions
import com.musiclea.app.platform.PowerampLyricsRequest

/**
 * The shell: the room, three places to go, and a dock that says whether anything is still coming
 * down.
 *
 * The scaffold paints nothing so the backdrop's lights reach the whole window, including behind the
 * status and navigation bars. Settings is not one of the three: it is pushed over the screen that
 * starts a download, and while it is open the dock steps out of the way so the page is read as a
 * page and not as a place.
 */
@Composable
fun MusicLeaApp(
    modifier: Modifier = Modifier,
    viewModel: AppViewModel = koinViewModel(),
    updateViewModel: UpdateViewModel = koinViewModel(),
    sharedLink: String? = null,
    onSharedLinkConsumed: () -> Unit = {},
    powerampTrack: PowerampLyricsRequest? = null,
    onPowerampTrackConsumed: () -> Unit = {},
) {
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val initialPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {}
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("app_onboarding", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("asked_initial_permissions", false)) {
            prefs.edit().putBoolean("asked_initial_permissions", true).apply()
            val missing = MediaPermissions.initialRuntimePermissions(Build.VERSION.SDK_INT)
                .filter { perm ->
                    ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                }
            if (missing.isNotEmpty()) {
                initialPermissionsLauncher.launch(missing.toTypedArray())
            }
        }
    }

    // A link shared from another app waits here until the home screen asks the user about it. It
    // is held in saveable state so a rotation while the dialog is on screen does not lose it.
    var pendingSharedLink by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPowerampTrack by remember { mutableStateOf<PowerampLyricsRequest?>(null) }
    LaunchedEffect(sharedLink) {
        val link = sharedLink ?: return@LaunchedEffect
        pendingSharedLink = link
        onSharedLinkConsumed()
        navController.navigateToTab(MusicLeaDestination.Home)
    }
    LaunchedEffect(powerampTrack) {
        val track = powerampTrack ?: return@LaunchedEffect
        pendingPowerampTrack = track
        onPowerampTrackConsumed()
        navController.navigateToTab(MusicLeaDestination.Lyrics)
    }

    StudioBackdrop(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (currentRoute != SETTINGS_ROUTE) {
                    Box(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        GlassDock(
                            selectedRoute = currentRoute ?: MusicLeaDestination.Home.route,
                            activeDownloads = activeDownloads,
                            onSelect = { navController.navigateToTab(it) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            // A transparent Scaffold cannot tell Compose which colour text should inherit, so an
            // uncoloured Text falls back to black — invisible over this room's dark glass. The
            // scheme's own text colour is provided once here, at the root of every screen.
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            ) {
                NavHost(
                    navController = navController,
                    startDestination = MusicLeaDestination.Home.route,
                    modifier = Modifier.padding(innerPadding),
                ) {
                    composable(MusicLeaDestination.Home.route) {
                        HomeRoute(
                            onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
                            sharedLink = pendingSharedLink,
                            onSharedLinkHandled = { pendingSharedLink = null },
                        )
                    }
                    composable(MusicLeaDestination.Downloads.route) { DownloadsRoute() }
                    composable(MusicLeaDestination.Lyrics.route) {
                        LyricsRoute(
                            incomingPowerampTrack = pendingPowerampTrack,
                            onPowerampTrackHandled = { pendingPowerampTrack = null },
                        )
                    }
                    composable(SETTINGS_ROUTE) {
                        SettingsRoute(
                            onBack = { navController.popBackStack() },
                            updateViewModel = updateViewModel,
                        )
                    }
                }
            }
        }
    }

    // The notice lives in the shell, not in a screen: it belongs to the app, and it has to be
    // visible wherever the user happens to be when it arrives.
    updateState.available?.let { update ->
        UpdateDialog(
            update = update,
            installedVersion = updateState.installedVersion,
            downloadState = updateState.downloadState,
            onDownload = updateViewModel::onDownload,
            onCancelDownload = updateViewModel::onCancelDownload,
            onOpenRelease = { openPage(context, update.releaseUrl) },
            onDismiss = updateViewModel::onDismiss,
        )
    }

    if (updateState.needsInstallPermission) {
        InstallPermissionDialog(
            onOpenSettings = updateViewModel::onOpenInstallPermissionSettings,
            onRetry = updateViewModel::onRetryInstall,
            onDismiss = updateViewModel::onDismissInstallPermission,
        )
    }
}

/** Opens the release page, for the releases that publish no verifiable APK. */
private fun openPage(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

private fun NavHostController.navigateToTab(destination: MusicLeaDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
