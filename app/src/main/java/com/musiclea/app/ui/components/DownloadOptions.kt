package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions

/**
 * The two choices that decide what a finished file is.
 *
 * The format comes first because it decides the container the cover and the tags travel in. The
 * quality comes second because it decides how much of the source survives. These controls never
 * sit on a screen on their own; they live in a sheet that is opened on demand.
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

/** The format as the file will be named, not as the enum spells it. */
fun AudioFormat.label(): String = when (this) {
    AudioFormat.OPUS -> "Opus"
    AudioFormat.M4A -> "M4A"
}

/** The quality as a short label: a profile, not a promise of a bitrate. */
fun AudioQuality.label(): String = when (this) {
    AudioQuality.AUTO -> "Auto"
    AudioQuality.Q96 -> "96"
    AudioQuality.Q128 -> "128"
    AudioQuality.Q160 -> "160"
    AudioQuality.Q192 -> "192"
}

/**
 * Says what the format costs: both come from the source, and neither is rebuilt unless the source
 * does not stream it.
 */
private fun AudioFormat.explanation(): String = when (this) {
    AudioFormat.OPUS ->
        "Repackaged, not re-encoded: the source audio in the smallest container."

    AudioFormat.M4A ->
        "AAC in an MP4 container. Copied when the source sends AAC, converted only when it does not. Plays on almost anything."
}

private fun DownloadOptions.qualityExplanation(): String = when (quality) {
    AudioQuality.AUTO ->
        "Keeps whatever the source sends, usually its highest audio, which is about 142 kbps."

    AudioQuality.Q96 ->
        "Re-encodes the source down to about 96 kbps. The smallest file, and audibly poorer than the original."

    AudioQuality.Q128 ->
        "Re-encodes the source down to about 128 kbps. Smaller than the original, with a small loss."

    AudioQuality.Q160 ->
        "Keeps the source as it is: YouTube's ceiling is already below 160 kbps, so there is nothing to gain by encoding up."

    AudioQuality.Q192 ->
        "The maximum. On YouTube the source never reaches it, so the file is kept as the source sent it."
}
