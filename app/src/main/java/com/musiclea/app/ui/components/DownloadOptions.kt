package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.ResolutionCap

/**
 * The changes the download settings section can make.
 *
 * They travel together because they are one decision: what a finished file is. Passing them as
 * one object keeps the screen's signature readable, and every control has to say what it changes.
 */
data class DownloadSettingsActions(
    val onFormatChange: (AudioFormat) -> Unit = {},
    val onQualityChange: (AudioQuality) -> Unit = {},
    val onAskQualityChange: (Boolean) -> Unit = {},
    val onEmbedCoverChange: (Boolean) -> Unit = {},
    val onCropCoverChange: (Boolean) -> Unit = {},
    val onCleanJunkTagsChange: (Boolean) -> Unit = {},
    val onCleanTitleChange: (Boolean) -> Unit = {},
    val onCleanFileNameChange: (Boolean) -> Unit = {},
    val onDuplicatePolicyChange: (DuplicatePolicy) -> Unit = {},
    val onFolderLayoutChange: (FolderLayout) -> Unit = {},
    val onNamePatternChange: (NamePattern) -> Unit = {},
    val onResolutionCapChange: (ResolutionCap) -> Unit = {},
    val onMaxConcurrentDownloadsChange: (MaxConcurrentDownloads) -> Unit = {},
    val onDownloadSubtitlesChange: (Boolean) -> Unit = {},
)

/**
 * The choices that decide what a video file is.
 *
 * They live apart from the audio ones because they answer a different question: the audio panel
 * says which container the sound is delivered in, and this one says how big the image is allowed
 * to be. The video itself is chosen in the home screen, where the qualities the source really
 * offers are listed.
 */
@Composable
fun VideoSettingsPanel(
    options: DownloadOptions,
    actions: DownloadSettingsActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ChoiceRow(
            title = "Maximum resolution",
            description = "The video qualities the app offers never go over this height. The " +
                "qualities you can pick are the ones the source really has, so a link with no " +
                "1080p stream is never promised one.",
            choices = ResolutionCap.entries,
            selected = options.resolutionCap,
            label = { it.label() },
            onSelect = actions.onResolutionCapChange,
        )

        SwitchRow(
            title = "Download subtitles when requested",
            description = "The video section lists the subtitle languages a link has and embeds " +
                "the one you pick in the video file. With this off, no subtitle is listed or " +
                "downloaded.",
            checked = options.downloadSubtitles,
            onCheckedChange = actions.onDownloadSubtitlesChange,
        )
    }
}

/**
 * The choices that decide what the sound in a file is.
 *
 * They live apart from the general ones because they answer a different question: the container
 * the sound is delivered in, how much of the source survives and which stream the source offers.
 * The last one only makes sense for audio, so it belongs here too.
 */
@Composable
fun AudioSettingsPanel(
    options: DownloadOptions,
    actions: DownloadSettingsActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                    onClick = { actions.onFormatChange(format) },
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
                    onClick = { actions.onQualityChange(quality) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AudioQuality.entries.size,
                    ),
                    label = { Text(quality.label()) },
                )
            }
        }

        SwitchRow(
            title = "Ask which stream to use",
            description = "After the link is read, the app lists the audio streams the source " +
                "offers and waits for your choice before it starts.",
            checked = options.askQualityOnPaste,
            onCheckedChange = actions.onAskQualityChange,
        )
    }
}

/**
 * Every choice that decides what a finished file is, whatever the medium is.
 *
 * The cover, the tags and the name travel with both the music and the video, and so does how
 * many downloads run at once. Each one says what it does: a switch with an unexplained label is
 * a guess the user has to make.
 */
@Composable
fun DownloadSettingsPanel(
    options: DownloadOptions,
    actions: DownloadSettingsActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SwitchRow(
            title = "Embed the cover",
            description = "The picture travels inside the file, so it is there even when the file " +
                "is moved to another device.",
            checked = options.embedCover,
            onCheckedChange = actions.onEmbedCoverChange,
        )

        SwitchRow(
            title = "Crop the cover",
            description = "Cuts the picture to a square, centered, before it is embedded.",
            checked = options.cropCover,
            // Cropping is part of embedding: with the cover off there is nothing to crop.
            enabled = options.embedCover,
            onCheckedChange = actions.onCropCoverChange,
        )

        SwitchRow(
            title = "Remove the catalog tags",
            description = "Drops the tags the source adds for its own catalog: genre, synopsis, " +
                "purl and comment.",
            checked = options.cleanJunkTags,
            onCheckedChange = actions.onCleanJunkTagsChange,
        )

        SwitchRow(
            title = "Clean the title tag",
            description = "Removes the decoration around the title, like (Official Video) or " +
                "- Topic.",
            checked = options.cleanTitle,
            onCheckedChange = actions.onCleanTitleChange,
        )

        SwitchRow(
            title = "Clean the file name",
            description = "Applies the same cleanup to the name of the published file.",
            checked = options.cleanFileName,
            onCheckedChange = actions.onCleanFileNameChange,
        )

        ChoiceRow(
            title = "When the song is already in the collection",
            description = options.duplicatePolicy.explanation(),
            choices = DuplicatePolicy.entries,
            selected = options.duplicatePolicy,
            label = { it.label() },
            onSelect = actions.onDuplicatePolicyChange,
        )

        ChoiceRow(
            title = "Where the file goes",
            description = options.folderLayout.explanation(),
            choices = FolderLayout.entries,
            selected = options.folderLayout,
            label = { it.label() },
            onSelect = actions.onFolderLayoutChange,
        )

        ChoiceRow(
            title = "How the file is named",
            description = options.namePattern.explanation(),
            choices = NamePattern.entries,
            selected = options.namePattern,
            label = { it.label() },
            onSelect = actions.onNamePatternChange,
        )

        ChoiceRow(
            title = "Maximum simultaneous downloads",
            description = "How many downloads may run at the same time. The rest wait their turn, " +
                "still queued, so the phone is not asked to do everything at once. A playlist " +
                "already runs one entry at a time.",
            choices = MaxConcurrentDownloads.entries,
            selected = options.maxConcurrentDownloads,
            label = { it.label() },
            onSelect = actions.onMaxConcurrentDownloadsChange,
        )
    }
}

/** One switch, with the sentence that says what turning it on does. */
@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/** One choice between a few values, with the sentence that says what each one means. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    description: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = choice == selected,
                    onClick = { onSelect(choice) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = choices.size,
                    ),
                    label = { Text(label(choice)) },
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

/** The duplicate policy as a short label: what the app does, in one word. */
fun DuplicatePolicy.label(): String = when (this) {
    DuplicatePolicy.ASK -> "Ask"
    DuplicatePolicy.SKIP -> "Skip"
    DuplicatePolicy.REPLACE -> "Replace"
    DuplicatePolicy.KEEP_BOTH -> "Both"
}

/** The folder layout as a short label: the level that is added to the collection. */
fun FolderLayout.label(): String = when (this) {
    FolderLayout.FLAT -> "Flat"
    FolderLayout.ARTIST -> "Artist"
    FolderLayout.ARTIST_ALBUM -> "Album"
    FolderLayout.PLAYLIST -> "Playlist"
}

/** The name pattern as a short label: the shape of the name, without the extension. */
fun NamePattern.label(): String = when (this) {
    NamePattern.TITLE_ARTIST -> "Title - Artist"
    NamePattern.INDEX_TITLE -> "01 - Title"
    NamePattern.TITLE -> "Title"
}

/** The resolution ceiling as a short label: the height, in the words people use. */
fun ResolutionCap.label(): String = when (this) {
    ResolutionCap.P480 -> "480p"
    ResolutionCap.P720 -> "720p"
    ResolutionCap.P1080 -> "1080p"
}

/** The number of downloads that may run at once, said the way the setting says it. */
fun MaxConcurrentDownloads.label(): String = limit.toString()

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

/** What the app does when the song is already in the collection. */
private fun DuplicatePolicy.explanation(): String = when (this) {
    DuplicatePolicy.ASK ->
        "Asks before downloading a song that is already there, and then offers to replace it or to keep both."

    DuplicatePolicy.SKIP ->
        "Keeps the file that is already there and does not download the song again."

    DuplicatePolicy.REPLACE ->
        "Downloads the song again and replaces the file that is already there."

    DuplicatePolicy.KEEP_BOTH ->
        "Downloads the song again and keeps both files."
}

/** Where the published file lands under the collection. */
private fun FolderLayout.explanation(): String = when (this) {
    FolderLayout.FLAT ->
        "Every file goes straight to Music/MusicLea/."

    FolderLayout.ARTIST ->
        "Every file goes to Music/MusicLea/<artist>/."

    FolderLayout.ARTIST_ALBUM ->
        "Every file goes to Music/MusicLea/<artist>/<album>/."

    FolderLayout.PLAYLIST ->
        "Every file goes to Music/MusicLea/<playlist>/."
}

/** How the published file is named. */
private fun NamePattern.explanation(): String = when (this) {
    NamePattern.TITLE_ARTIST ->
        "Title - Artist.ext, the name most players read best."

    NamePattern.INDEX_TITLE ->
        "01 - Title.ext, with the track number when the source has one."

    NamePattern.TITLE ->
        "Title.ext, with nothing else in the name."
}
