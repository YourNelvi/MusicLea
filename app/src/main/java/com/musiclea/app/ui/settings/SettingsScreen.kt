package com.musiclea.app.ui.settings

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.R
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.acceptsQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        state = state,
        onFormatChange = viewModel::onFormatChange,
        onQualityChange = viewModel::onQualityChange,
        onUpdateEngine = viewModel::onUpdateEngine,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onUpdateEngine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var openLicense by remember { mutableStateOf<LicenseEntry?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionTitle("Downloads")
        DownloadChooser(
            options = state.downloadOptions,
            onFormatChange = onFormatChange,
            onQualityChange = onQualityChange,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        SectionTitle("About")
        ListItem(
            headlineContent = { Text("Version") },
            supportingContent = { Text(appVersion(context)) },
        )
        ListItem(
            headlineContent = { Text("Package") },
            supportingContent = { Text(context.packageName) },
        )
        ListItem(
            headlineContent = { Text("Theme") },
            supportingContent = { Text("Follows the system, with dynamic color on Android 12 and later") },
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        SectionTitle("Download engine")
        ListItem(
            headlineContent = { Text("Engine version") },
            supportingContent = {
                Text(state.engineVersion ?: "The bundled version, not updated yet")
            },
        )
        ListItem(
            headlineContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
            },
            supportingContent = {
                Text(
                    "The sources this app reads change often. Updating the engine is what keeps downloads working.",
                )
            },
        )
        state.message?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        SectionTitle("Distribution")
        ListItem(
            headlineContent = { Text("Channel") },
            supportingContent = { Text("GitHub Releases") },
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        SectionTitle("Licenses")
        LICENSE_ENTRIES.forEach { entry ->
            ListItem(
                headlineContent = { Text(entry.name) },
                supportingContent = { Text(entry.license) },
                modifier = Modifier.clickableRow { openLicense = entry },
            )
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
 * The two choices that decide what a finished file is.
 *
 * The format comes first because it decides whether the second question has an answer: a lossless
 * file keeps everything, so there is no ceiling left to pick.
 */
@Composable
private fun DownloadChooser(
    options: DownloadOptions,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Format",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = options.format.explanation(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AudioFormat.entries.forEachIndexed { index, format ->
                SegmentedButton(
                    selected = format == options.format,
                    onClick = { onFormatChange(format) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AudioFormat.entries.size,
                    ),
                    label = { Text(format.label()) },
                )
            }
        }

        Text(
            text = "Quality",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = options.qualityExplanation(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AudioQuality.entries.forEachIndexed { index, quality ->
                SegmentedButton(
                    selected = quality == options.quality,
                    onClick = { onQualityChange(quality) },
                    enabled = options.format.acceptsQuality,
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AudioQuality.entries.size,
                    ),
                    label = { Text(quality.label()) },
                )
            }
        }

        Text(
            text = "These choices apply to downloads started from now on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun AudioFormat.label(): String = when (this) {
    AudioFormat.OPUS -> "Opus"
    AudioFormat.M4A -> "M4A"
    AudioFormat.MP3 -> "MP3"
    AudioFormat.FLAC -> "FLAC"
}

/**
 * Says what the format costs, because the two cheap ones and the two converted ones are not the
 * same kind of choice: one keeps the source, the other rebuilds it.
 */
private fun AudioFormat.explanation(): String = when (this) {
    AudioFormat.OPUS ->
        "Repackaged, not re-encoded: the source audio in the smallest container."

    AudioFormat.M4A ->
        "Streamed as the source sends it. Plays on almost anything."

    AudioFormat.MP3 ->
        "Converted from the source. The format every player reads, and the oldest codec here."

    AudioFormat.FLAC ->
        "Converted to lossless. Several times larger, and never better than the source."
}

private fun AudioQuality.label(): String = when (this) {
    AudioQuality.BEST -> "Best"
    AudioQuality.HIGH -> "High"
    AudioQuality.MEDIUM -> "Medium"
}

private fun DownloadOptions.qualityExplanation(): String = when {
    !format.acceptsQuality ->
        "FLAC keeps every sample, so a bitrate ceiling does not apply. The format you start from decides the size."

    quality == AudioQuality.BEST ->
        "Keeps whatever the source sends, usually its highest audio, which is about 160 kbps."

    quality == AudioQuality.HIGH ->
        "Leaves out sources above roughly 160 kbps, so the file gets smaller than the original."

    else ->
        "Leaves out sources above roughly 96 kbps. The smallest file, and audibly poorer than the original."
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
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
    val context = LocalContext.current
    val text by produceState(initialValue = "", resourceId) {
        value = withContext(Dispatchers.IO) {
            context.resources.openRawResource(resourceId).bufferedReader().use { it.readText() }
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

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = clickable(onClick = onClick)

private val LICENSE_ENTRIES = listOf(
    LicenseEntry("MusicLea", "GNU General Public License v3.0", R.raw.gpl_3_0),
    LicenseEntry("yt-dlp", "Unlicense", R.raw.unlicense),
    LicenseEntry(
        "youtubedl-android",
        "GNU General Public License v3.0",
        R.raw.gpl_3_0,
    ),
)
