package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.BandwidthLimit
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResultNotifications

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
    val onBandwidthLimitChange: (BandwidthLimit) -> Unit = {},
    val onWifiOnlyChange: (Boolean) -> Unit = {},
    val onChargingOnlyChange: (Boolean) -> Unit = {},
    val onResumeInterruptedChange: (Boolean) -> Unit = {},
    val onResultNotificationsChange: (ResultNotifications) -> Unit = {},
    val onDownloadSubtitlesChange: (Boolean) -> Unit = {},
    val onEmbedLyricsChange: (Boolean) -> Unit = {},
    val onSaveLrcFileChange: (Boolean) -> Unit = {},
    val onLyricsModeChange: (LyricsMode) -> Unit = {},
    val onAudioFolderChange: (String) -> Unit = {},
    val onVideoFolderChange: (String) -> Unit = {},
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
            title = "Resolución máxima",
            description = "Las calidades de video que ofrece la app nunca superan esta altura. " +
                "Las opciones disponibles son las que realmente ofrece la fuente, así que nunca " +
                "se promete 1080p si el enlace no lo tiene.",
            choices = ResolutionCap.entries,
            selected = options.resolutionCap,
            label = { it.label() },
            onSelect = actions.onResolutionCapChange,
        )

        SwitchRow(
            title = "Descargar subtítulos al solicitarlo",
            description = "La sección de video muestra los idiomas de subtítulos del enlace e " +
                "incrusta el que elijas en el archivo. Si está desactivado, no se buscan ni " +
                "descargan subtítulos.",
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
            text = "Formato",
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
            text = "Calidad",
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
            title = "Preguntar qué flujo usar",
            description = "Al leer el enlace, la app muestra los flujos de audio disponibles en " +
                "la fuente y espera tu elección antes de descargar.",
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
            title = "Incrustar carátula",
            description = "La imagen se guarda dentro del archivo para conservarla incluso si " +
                "mueves el archivo a otro dispositivo.",
            checked = options.embedCover,
            onCheckedChange = actions.onEmbedCoverChange,
        )

        SwitchRow(
            title = "Recortar carátula",
            description = "Recorta la imagen a un cuadrado centrado antes de incrustarla.",
            checked = options.cropCover,
            // Cropping is part of embedding: with the cover off there is nothing to crop.
            enabled = options.embedCover,
            onCheckedChange = actions.onCropCoverChange,
        )

        SwitchRow(
            title = "Incrustar letras al descargar",
            description = "Busca la letra en LRCLIB y la guarda dentro del archivo para que " +
                "reproductores como Poweramp la muestren sin usar otra app.",
            checked = options.embedLyrics,
            onCheckedChange = actions.onEmbedLyricsChange,
        )

        SwitchRow(
            title = "Exportar archivo .lrc",
            description = "Habilita el botón para guardar archivos .lrc en Download/SoundReel/Lyrics desde Letras.",
            checked = options.saveLrcFile,
            onCheckedChange = actions.onSaveLrcFileChange,
        )

        ChoiceRow(
            title = "Formato de letra",
            description = options.lyricsMode.explanation(),
            choices = LyricsMode.entries,
            selected = options.lyricsMode,
            label = { it.label() },
            onSelect = actions.onLyricsModeChange,
        )

        SwitchRow(
            title = "Eliminar etiquetas de catálogo",
            description = "Quita las etiquetas extra que añade la fuente: género, sinopsis, " +
                "purl y comentarios.",
            checked = options.cleanJunkTags,
            onCheckedChange = actions.onCleanJunkTagsChange,
        )

        SwitchRow(
            title = "Limpiar etiqueta de título",
            description = "Quita textos decorativos del título, como (Official Video) o - Topic.",
            checked = options.cleanTitle,
            onCheckedChange = actions.onCleanTitleChange,
        )

        SwitchRow(
            title = "Limpiar nombre del archivo",
            description = "Aplica la misma limpieza al nombre del archivo guardado.",
            checked = options.cleanFileName,
            onCheckedChange = actions.onCleanFileNameChange,
        )

        ChoiceRow(
            title = "Si la canción ya está en la colección",
            description = options.duplicatePolicy.explanation(),
            choices = DuplicatePolicy.entries,
            selected = options.duplicatePolicy,
            label = { it.label() },
            onSelect = actions.onDuplicatePolicyChange,
        )

        ChoiceRow(
            title = "Dónde se guarda el archivo",
            description = options.folderLayout.explanation(),
            choices = FolderLayout.entries,
            selected = options.folderLayout,
            label = { it.label() },
            onSelect = actions.onFolderLayoutChange,
        )

        ChoiceRow(
            title = "Cómo se nombra el archivo",
            description = options.namePattern.explanation(),
            choices = NamePattern.entries,
            selected = options.namePattern,
            label = { it.label() },
            onSelect = actions.onNamePatternChange,
        )

        ChoiceRow(
            title = "Descargas simultáneas máximas",
            description = "Cuántas descargas pueden ejecutarse a la vez, tanto individuales como en " +
                "playlists. El resto espera en cola para no saturar el teléfono.",
            choices = MaxConcurrentDownloads.entries,
            selected = options.maxConcurrentDownloads,
            label = { it.label() },
            onSelect = actions.onMaxConcurrentDownloadsChange,
        )

        ChoiceRow(
            title = "Límite de velocidad",
            description = "Limita el ancho de banda por descarga para no saturar tu red al bajar playlists.",
            choices = BandwidthLimit.entries,
            selected = options.bandwidthLimit,
            label = { it.label() },
            onSelect = actions.onBandwidthLimitChange,
        )

        SwitchRow(
            title = "Solo descargar con Wi-Fi",
            description = "Evita usar datos móviles al iniciar o reintentar descargas.",
            checked = options.wifiOnly,
            onCheckedChange = actions.onWifiOnlyChange,
        )

        SwitchRow(
            title = "Solo descargar mientras carga",
            description = "Pide tener el teléfono conectado al cargador para iniciar o reintentar descargas.",
            checked = options.chargingOnly,
            onCheckedChange = actions.onChargingOnlyChange,
        )

        SwitchRow(
            title = "Reanudar descargas interrumpidas",
            description = "Al volver a abrir la app, continúa las descargas que quedaron a medias aprovechando los archivos parciales.",
            checked = options.resumeInterrupted,
            onCheckedChange = actions.onResumeInterruptedChange,
        )

        ChoiceRow(
            title = "Notificaciones de resultados",
            description = options.resultNotifications.explanation(),
            choices = ResultNotifications.entries,
            selected = options.resultNotifications,
            label = { it.label() },
            onSelect = actions.onResultNotificationsChange,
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    title: String,
    description: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val useFlowChips = choices.size >= 4 && choices.any { label(it).length > 8 }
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
        if (useFlowChips) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                choices.forEach { choice ->
                    GlassChoice(
                        label = label(choice),
                        selected = choice == selected,
                        onClick = { onSelect(choice) },
                    )
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                choices.forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = choice == selected,
                        onClick = { onSelect(choice) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = choices.size,
                        ),
                        label = {
                            Text(
                                text = label(choice),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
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
    DuplicatePolicy.ASK -> "Preguntar"
    DuplicatePolicy.SKIP -> "Omitir"
    DuplicatePolicy.REPLACE -> "Reemplazar"
    DuplicatePolicy.KEEP_BOTH -> "Ambos"
}

/** The folder layout as a short label: the level that is added to the collection. */
fun FolderLayout.label(): String = when (this) {
    FolderLayout.FLAT -> "Plana"
    FolderLayout.ARTIST -> "Artista"
    FolderLayout.ARTIST_ALBUM -> "Álbum"
    FolderLayout.PLAYLIST -> "Playlist"
}

/** The name pattern as a short label: the shape of the name, without the extension. */
fun NamePattern.label(): String = when (this) {
    NamePattern.TITLE_ARTIST -> "Título - Artista"
    NamePattern.INDEX_TITLE -> "01 - Título"
    NamePattern.TITLE -> "Título"
}

/** The resolution ceiling as a short label: the height, in the words people use. */
fun ResolutionCap.label(): String = when (this) {
    ResolutionCap.P480 -> "480p"
    ResolutionCap.P720 -> "720p"
    ResolutionCap.P1080 -> "1080p"
}

/** The number of downloads that may run at once, said the way the setting says it. */
fun MaxConcurrentDownloads.label(): String = limit.toString()

fun BandwidthLimit.label(): String = when (this) {
    BandwidthLimit.UNLIMITED -> "Sin límite"
    BandwidthLimit.MB_5 -> "5 MB/s"
    BandwidthLimit.MB_2 -> "2 MB/s"
    BandwidthLimit.MB_1 -> "1 MB/s"
    BandwidthLimit.KB_500 -> "500 KB/s"
}

/**
 * Says what the format costs: both come from the source, and neither is rebuilt unless the source
 * does not stream it.
 */
private fun AudioFormat.explanation(): String = when (this) {
    AudioFormat.OPUS ->
        "Reempaquetado, sin recodificar: el audio original en el contenedor más ligero."

    AudioFormat.M4A ->
        "AAC en contenedor MP4. Se copia directo cuando la fuente envía AAC y solo se convierte si no. Compatible con casi cualquier reproductor."
}

private fun DownloadOptions.qualityExplanation(): String = when (quality) {
    AudioQuality.AUTO ->
        "Conserva lo que envía la fuente, normalmente su mayor calidad de audio (alrededor de 142 kbps)."

    AudioQuality.Q96 ->
        "Recodifica la fuente a unos 96 kbps. Archivo más pequeño, con menor fidelidad que el original."

    AudioQuality.Q128 ->
        "Recodifica la fuente a unos 128 kbps. Más ligero que el original, con una ligera pérdida."

    AudioQuality.Q160 ->
        "Conserva la fuente tal cual: el tope de YouTube está por debajo de 160 kbps, así que no se gana nada subiendo el bitrate."

    AudioQuality.Q192 ->
        "El máximo. En YouTube la fuente no llega a este valor, así que se guarda tal como la envía la fuente."
}

/** What the app does when the song is already in the collection. */
private fun DuplicatePolicy.explanation(): String = when (this) {
    DuplicatePolicy.ASK ->
        "Pregunta antes de volver a descargar una canción existente y te deja reemplazarla o conservar ambas."

    DuplicatePolicy.SKIP ->
        "Conserva el archivo existente y no vuelve a descargar la canción."

    DuplicatePolicy.REPLACE ->
        "Descarga la canción de nuevo y reemplaza el archivo existente."

    DuplicatePolicy.KEEP_BOTH ->
        "Descarga la canción de nuevo y conserva ambos archivos."
}

/** Where the published file lands under the collection. */
private fun FolderLayout.explanation(): String = when (this) {
    FolderLayout.FLAT ->
        "Todos los archivos van directo a Music/SoundReel/."

    FolderLayout.ARTIST ->
        "Cada archivo va a Music/SoundReel/<artista>/."

    FolderLayout.ARTIST_ALBUM ->
        "Cada archivo va a Music/SoundReel/<artista>/<álbum>/."

    FolderLayout.PLAYLIST ->
        "Cada archivo va a Music/SoundReel/<playlist>/."
}

/** How the published file is named. */
private fun NamePattern.explanation(): String = when (this) {
    NamePattern.TITLE_ARTIST ->
        "Título - Artista.ext, el formato que mejor leen la mayoría de reproductores."

    NamePattern.INDEX_TITLE ->
        "01 - Título.ext, con el número de pista cuando la fuente lo incluye."

    NamePattern.TITLE ->
        "Título.ext, sin información adicional en el nombre."
}

private fun LyricsMode.label(): String = when (this) {
    LyricsMode.SYNCED -> "Sincronizada (LRC)"
    LyricsMode.PLAIN -> "Texto plano"
}

private fun LyricsMode.explanation(): String = when (this) {
    LyricsMode.SYNCED ->
        "Incluye marcas de tiempo para seguir la canción; si no hay versión sincronizada, " +
            "usa texto plano."

    LyricsMode.PLAIN ->
        "Guarda solo el texto de la letra sin marcas de tiempo."
}

fun ResultNotifications.label(): String = when (this) {
    ResultNotifications.SUMMARY -> "Resumen"
    ResultNotifications.EACH -> "Individual"
    ResultNotifications.NONE -> "Ninguna"
}

private fun ResultNotifications.explanation(): String = when (this) {
    ResultNotifications.SUMMARY ->
        "Una sola notificación que actualiza el conteo (ej. 12 completadas · 2 con error). Ideal para playlists."

    ResultNotifications.EACH ->
        "Una notificación separada por cada descarga que termine o falle."

    ResultNotifications.NONE ->
        "No muestra avisos al terminar; solo la notificación mientras descarga."
}
