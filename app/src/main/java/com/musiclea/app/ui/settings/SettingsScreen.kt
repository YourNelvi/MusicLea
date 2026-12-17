package com.musiclea.app.ui.settings

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.tooling.preview.Preview
import com.musiclea.app.data.engine.readJarText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.R
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.ui.components.AudioSettingsPanel
import com.musiclea.app.ui.components.DownloadSettingsActions
import com.musiclea.app.ui.components.DownloadSettingsPanel
import com.musiclea.app.ui.components.TonalSection
import com.musiclea.app.ui.components.VideoSettingsPanel
import com.musiclea.app.ui.theme.MusicLeaTheme
import com.musiclea.app.ui.update.UpdateUiState
import com.musiclea.app.ui.update.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    updateViewModel: UpdateViewModel,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        state = state,
        downloadActions = DownloadSettingsActions(
            onFormatChange = viewModel::onFormatChange,
            onQualityChange = viewModel::onQualityChange,
            onAskQualityChange = viewModel::onAskQualityChange,
            onEmbedCoverChange = viewModel::onEmbedCoverChange,
            onCropCoverChange = viewModel::onCropCoverChange,
            onCleanJunkTagsChange = viewModel::onCleanJunkTagsChange,
            onCleanTitleChange = viewModel::onCleanTitleChange,
            onCleanFileNameChange = viewModel::onCleanFileNameChange,
            onDuplicatePolicyChange = viewModel::onDuplicatePolicyChange,
            onFolderLayoutChange = viewModel::onFolderLayoutChange,
            onNamePatternChange = viewModel::onNamePatternChange,
            onResolutionCapChange = viewModel::onResolutionCapChange,
            onMaxConcurrentDownloadsChange = viewModel::onMaxConcurrentDownloadsChange,
            onDownloadSubtitlesChange = viewModel::onDownloadSubtitlesChange,
        ),
        onUpdateEngine = viewModel::onUpdateEngine,
        onImportCookies = viewModel::onImportCookies,
        onValidateCookies = viewModel::onValidateCookies,
        onClearCookies = viewModel::onClearCookies,
        updateState = updateState,
        onEnabledChange = updateViewModel::onEnabledChange,
        onIntervalChange = updateViewModel::onIntervalChange,
        onCheckNow = { updateViewModel.check(force = true) },
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Everything the app can be told, grouped into tonal sheets instead of rows split by lines.
 *
 * This is not a tab: it is pushed from the screen that starts a download, so it opens with a way
 * back. The format and the quality here are the same controls the sheet offers, reading and
 * writing the same stored choice.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    downloadActions: DownloadSettingsActions = DownloadSettingsActions(),
    onUpdateEngine: () -> Unit,
    onImportCookies: (CookieStoreId, String?) -> Unit,
    onValidateCookies: (CookieStoreId) -> Unit,
    onClearCookies: (CookieStoreId) -> Unit,
    updateState: UpdateUiState = UpdateUiState(),
    onEnabledChange: (Boolean) -> Unit = {},
    onIntervalChange: (UpdateCheckInterval) -> Unit = {},
    onCheckNow: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var openLicense by remember { mutableStateOf<LicenseEntry?>(null) }
    var importTarget by rememberSaveable { mutableStateOf<CookieStoreId?>(null) }

    // A jar is a few hundred kilobytes in the user's own export. The read is bounded so a file
    // picked by mistake cannot make the process hold all of it, and the whole import — read plus
    // write — stays off the main thread, because storing the jar is a disk write of that size.
    val cookiePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = importTarget
        importTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readJarText() }
                }.getOrNull()
                onImportCookies(target, text)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TonalSection(title = "Downloads") {
                DownloadSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            TonalSection(title = "Audio") {
                AudioSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            TonalSection(title = "Video") {
                VideoSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            TonalSection(title = "Accounts and sessions") {
                val connectable = state.accounts.filter { it.oauthSupported }
                Text(
                    text = "Some sources ask for a signed-in session before they answer. A " +
                        "cookies.txt file exported from your browser lets the engine read those " +
                        "pages instead of stopping at an age or bot check. Each platform keeps " +
                        "its own session, so a file imported here is never offered to another " +
                        "platform, and deleting one leaves the others alone. The files stay on " +
                        "this device and are never uploaded anywhere." +
                        if (connectable.isEmpty()) {
                            " Connecting an account is not offered: no platform publishes an " +
                                "official way to authorize downloading media."
                        } else {
                            " You can connect an account for " +
                                connectable.joinToString { it.label } + "."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                state.accounts.forEach { account ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(account.label) },
                            supportingContent = {
                                Column {
                                    Text(account.statusLabel)
                                    Text(
                                        text = "Method: ${account.methodLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (account.cookieCount > 0) {
                                        Text(
                                            text = "${account.cookieCount} cookies stored",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            colors = sectionItemColors(),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    importTarget = account.id
                                    cookiePicker.launch(arrayOf("*/*"))
                                },
                            ) {
                                Text(
                                    if (account.hasJar) {
                                        "Replace cookies.txt"
                                    } else {
                                        "Import cookies.txt"
                                    },
                                )
                            }
                            if (account.hasJar) {
                                TextButton(onClick = { onValidateCookies(account.id) }) {
                                    Text("Validate format")
                                }
                                TextButton(onClick = { onClearCookies(account.id) }) {
                                    Text("Delete cookies")
                                }
                            }
                        }
                    }
                }
                state.sessionMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "About") {
                ListItem(
                    headlineContent = { Text("Version") },
                    supportingContent = { Text(appVersion(context)) },
                    colors = sectionItemColors(),
                )
                ListItem(
                    headlineContent = { Text("Package") },
                    supportingContent = { Text(context.packageName) },
                    colors = sectionItemColors(),
                )
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text("Always dark, in MusicLea's own palette.") },
                    colors = sectionItemColors(),
                )
            }

            TonalSection(title = "Download engine") {
                ListItem(
                    headlineContent = { Text("Engine version") },
                    supportingContent = {
                        Text(state.engineVersion ?: "The bundled version, not updated yet")
                    },
                    colors = sectionItemColors(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isUpdating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    TextButton(onClick = onUpdateEngine, enabled = !state.isUpdating) {
                        Text(if (state.isUpdating) "Updating" else "Update engine")
                    }
                }
                Text(
                    text = "The sources this app reads change often. Updating the engine is what keeps downloads working.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                state.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Distribution") {
                ListItem(
                    headlineContent = { Text("Channel") },
                    supportingContent = { Text("GitHub Releases") },
                    colors = sectionItemColors(),
                )
            }

            TonalSection(title = "App updates") {
                ListItem(
                    headlineContent = { Text("Check for updates") },
                    supportingContent = {
                        Text(
                            if (updateState.enabled) {
                                updateIntervalDescription(updateState.interval)
                            } else {
                                "Off. The check reads a public GitHub repository, so it stays " +
                                    "off until the releases are published where the app can " +
                                    "read them."
                            }
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = updateState.enabled,
                            onCheckedChange = onEnabledChange,
                        )
                    },
                    colors = sectionItemColors(),
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    UpdateCheckInterval.entries.forEachIndexed { index, interval ->
                        SegmentedButton(
                            selected = interval == updateState.interval,
                            onClick = { onIntervalChange(interval) },
                            enabled = updateState.enabled,
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = UpdateCheckInterval.entries.size,
                            ),
                            label = { Text(interval.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (updateState.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    TextButton(
                        onClick = onCheckNow,
                        enabled = updateState.enabled && !updateState.checking,
                    ) {
                        Text(if (updateState.checking) "Checking" else "Check now")
                    }
                }
                Text(
                    text = "The check reads a public GitHub repository. The notice offers the " +
                        "APK only when the release publishes a SHA-256 this app can verify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                updateState.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Licenses") {
                LICENSE_ENTRIES.forEach { entry ->
                    ListItem(
                        headlineContent = { Text(entry.name) },
                        supportingContent = { Text(entry.license) },
                        colors = sectionItemColors(),
                        modifier = Modifier.clickableRow { openLicense = entry },
                    )
                }
            }
        }
    }

    openLicense?.let { entry ->
        LicenseDialog(
            title = "${entry.name} · ${entry.license}",
            resourceId = entry.resourceId,
            onDismiss = { openLicense = null },
        )
    }
}

/**
 * A license the app has to show.
 *
 * @property name the component the license belongs to.
 * @property license the name of the license.
 * @property resourceId the full text of the license, shipped with the app.
 */
private data class LicenseEntry(
    val name: String,
    val license: String,
    @param:RawRes val resourceId: Int,
)

@Composable
private fun LicenseDialog(
    title: String,
    @RawRes resourceId: Int,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val text by produceState(initialValue = "", resourceId) {
        value = withContext(Dispatchers.IO) {
            resources.openRawResource(resourceId).bufferedReader().use { it.readText() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

private fun appVersion(context: android.content.Context): String {
    @Suppress("DEPRECATION")
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}

/** What the chosen interval means, in one line, under the row title. */
private fun updateIntervalDescription(interval: UpdateCheckInterval): String = when (interval) {
    UpdateCheckInterval.DAILY -> "Checks for a new release when the app opens, once a day."
    UpdateCheckInterval.WEEKLY -> "Checks for a new release when the app opens, once a week."
    UpdateCheckInterval.MANUAL -> "Checks only when you ask for it."
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = clickable(onClick = onClick)

/**
 * A row that lets the section's own tone show through.
 *
 * `ListItem` fills with an opaque `surface` by default, which would punch a darker rectangle
 * through the tonal section and leave a bright hairline in every gap between the rows.
 */
@Composable
private fun sectionItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent)

private val LICENSE_ENTRIES = listOf(
    LicenseEntry("MusicLea", "GNU General Public License v3.0", R.raw.gpl_3_0),
    LicenseEntry("yt-dlp", "Unlicense", R.raw.unlicense),
    LicenseEntry(
        "youtubedl-android",
        "GNU General Public License v3.0",
        R.raw.gpl_3_0,
    ),
)

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    MusicLeaTheme {
        SettingsScreen(
            state = SettingsUiState(engineVersion = "2026.11.17"),
            onUpdateEngine = {},
            onImportCookies = { _, _ -> },
            onValidateCookies = {},
            onClearCookies = {},
            onBack = {},
        )
    }
}
