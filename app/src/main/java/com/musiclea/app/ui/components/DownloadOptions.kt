package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.acceptsQuality

/**
 * The two choices that decide what a finished file is.
 *
 * The format comes first because it decides whether the second question has an answer: a lossless
 * file keeps everything, so there is no ceiling left to pick. These controls never sit on a
 * screen on their own; they live in a sheet that is opened on demand.
 */
@Composable
fun DownloadOptionsChooser(
    options: DownloadOptions,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
}

/**
 * What the next download will produce, reached from the screen that starts it.
 *
 * The sheet is the only place these controls appear: the screen behind it shows the current
 * choice as a single line, so the link, the button and the choice are all the user has to read.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSetupSheet(
    options: DownloadOptions,
    onFormatChange: (AudioFormat) -> Unit,
    onQualityChange: (AudioQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Download setup",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "These choices apply to downloads started from now on.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            DownloadOptionsChooser(
                options = options,
                onFormatChange = onFormatChange,
                onQualityChange = onQualityChange,
            )
        }
    }
}

/** The format as the file will be named, not as the enum spells it. */
fun AudioFormat.label(): String = when (this) {
    AudioFormat.OPUS -> "Opus"
    AudioFormat.M4A -> "M4A"
    AudioFormat.MP3 -> "MP3"
    AudioFormat.FLAC -> "FLAC"
}

/** The quality as the choice it really is, for the one line the screen shows. */
fun AudioQuality.label(): String = when (this) {
    AudioQuality.BEST -> "Best"
    AudioQuality.HIGH -> "High"
    AudioQuality.MEDIUM -> "Medium"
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
