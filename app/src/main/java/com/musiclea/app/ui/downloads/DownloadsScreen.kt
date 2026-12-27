package com.musiclea.app.ui.downloads

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadErrorCode
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.cookieStoreIdFor
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.model.IN_FLIGHT_STATES
import com.musiclea.app.domain.session.WebLoginProviders
import com.musiclea.app.ui.session.WebLoginDialog
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.DownloadArtwork
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.GlassContainer
import com.musiclea.app.ui.components.GlassMainShape
import com.musiclea.app.ui.components.ScreenHeader
import com.musiclea.app.ui.components.TonalRow
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun DownloadsRoute(
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var handoffError by remember { mutableStateOf<String?>(null) }
    var reauthDownload by remember { mutableStateOf<Download?>(null) }

    DownloadsScreen(
        state = state,
        handoffError = handoffError,
        onOpen = { download ->
            val opened = context.openInPlayer(download.destinationUri, download.outputType)
            handoffError = if (opened) null else "Ninguna app en este dispositivo puede abrir ese archivo"
        },
        onShare = { download ->
            val shared = context.shareFile(download.destinationUri, download.outputType, download.title)
            handoffError = if (shared) null else "No se pudo compartir ese archivo"
        },
        onCancel = { download -> viewModel.cancel(download.id) },
        onRetry = { download -> viewModel.retry(download.id) },
        onDelete = { download -> viewModel.delete(download.id) },
        onClearFinished = viewModel::clearFinished,
        onRetryAllFailed = viewModel::retryAllFailed,
        onCancelAllActive = viewModel::cancelAllActive,
        onFilterChange = viewModel::onFilterChange,
        onSortChange = viewModel::onSortChange,
        onQueryChange = viewModel::onQueryChange,
        onReauth = { download -> reauthDownload = download },
        modifier = modifier,
    )

    reauthDownload?.let { download ->
        val config = cookieStoreIdFor(download.sourceUrl)?.let(WebLoginProviders::configFor)
        if (config != null) {
            WebLoginDialog(
                config = config,
                onCookiesCaptured = { netscapeJar ->
                    viewModel.onReauthenticateAndRetry(download, netscapeJar)
                    reauthDownload = null
                },
                onDismiss = { reauthDownload = null },
            )
        }
    }
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onOpen: (Download) -> Unit,
    onCancel: (Download) -> Unit,
    onFilterChange: (DownloadFilter) -> Unit,
    modifier: Modifier = Modifier,
    onSortChange: (DownloadSort) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onReauth: (Download) -> Unit = {},
    onRetry: (Download) -> Unit = {},
    onDelete: (Download) -> Unit = {},
    onClearFinished: () -> Unit = {},
    onRetryAllFailed: () -> Unit = {},
    onCancelAllActive: () -> Unit = {},
    onShare: (Download) -> Unit = {},
    handoffError: String? = null,
) {
    val visible = state.visibleDownloads
    val hasFinished = state.downloads.any { it.state !in IN_FLIGHT_STATES }
    val activeCount = state.downloads.count { it.state in IN_FLIGHT_STATES }
    val failedCount = state.downloads.count { it.state == DownloadState.FAILED }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Descargas",
            subtitle = state.summary(),
            trailing = if (hasFinished) {
                {
                    TextButton(onClick = onClearFinished) {
                        Text("Limpiar")
                    }
                }
            } else {
                null
            },
        )

        DownloadFilterRow(
            filter = state.filter,
            onSelect = onFilterChange,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        if (activeCount > 0 || failedCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (failedCount > 0) {
                    FilledTonalButton(
                        onClick = onRetryAllFailed,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reintentar todo ($failedCount)")
                    }
                }
                if (activeCount > 0) {
                    TextButton(onClick = onCancelAllActive) {
                        Text("Cancelar todo ($activeCount)")
                    }
                }
            }
        }

        if (state.downloads.isNotEmpty()) {
            DownloadSearchConsole(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp),
            )
            DownloadSortRow(
                sort = state.sort,
                onSelect = onSortChange,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        handoffError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        if (visible.isEmpty()) {
            EmptyDownloads(
                filter = state.filter,
                hasQuery = state.query.isNotBlank(),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = visible, key = { download -> download.id }) { download ->
                    DownloadRowCard(
                        download = download,
                        progress = state.progress[download.id],
                        transferStats = state.transferStats[download.id],
                        onOpen = onOpen,
                        onShare = { onShare(download) },
                        onCancel = { onCancel(download) },
                        onRetry = { onRetry(download) },
                        onDelete = { onDelete(download) },
                        onReauth = { onReauth(download) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadSearchConsole(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    GlassContainer(
        modifier = modifier.fillMaxWidth(),
        shape = GlassMainShape,
        contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        selected = focused,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { field ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = "Buscar por nombre o artista",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        field()
                    }
                },
            )
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Limpiar búsqueda",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadSortRow(
    sort: DownloadSort,
    onSelect: (DownloadSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DownloadSort.entries.forEach { option ->
            GlassChoice(
                label = option.label,
                selected = option == sort,
                onClick = { onSelect(option) },
            )
        }
    }
}

/**
 * The medium the queue is showing.
 *
 * The chips are the app's own: a queue that offers three choices has to look like the home
 * screen that offers the same kind of choice.
 */
@Composable
private fun DownloadFilterRow(
    filter: DownloadFilter,
    onSelect: (DownloadFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DownloadFilter.entries.forEach { option ->
            GlassChoice(
                label = option.label,
                selected = option == filter,
                onClick = { onSelect(option) },
            )
        }
    }
}

/**
 * One attempt, as a card.
 *
 * While the file is coming down its surface is raised a tone, because it is the row that is doing
 * something; a finished or failed one sits back down. The state itself lives on the artwork, so the
 * text column is left for the name and the facts.
 */
@Composable
private fun DownloadRowCard(
    download: Download,
    progress: Float?,
    transferStats: String? = null,
    onOpen: (Download) -> Unit,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onReauth: () -> Unit,
) {
    val row = downloadRow(download, progress, transferStats = transferStats)
    val failed = row.state == DownloadState.FAILED
    val active = row.state == DownloadState.DOWNLOADING
    val cancellable = row.state in IN_FLIGHT_STATES
    val retryable = row.state == DownloadState.FAILED || row.state == DownloadState.CANCELED
    val shareable = row.state == DownloadState.COMPLETED && download.destinationUri != null

    val open: (() -> Unit)? =
        if (download.state == DownloadState.COMPLETED && download.destinationUri != null) {
            { onOpen(download) }
        } else {
            null
        }

    TonalRow(
        modifier = Modifier.fillMaxWidth(),
        onClick = open,
        containerColor = if (active) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        DownloadArtwork(
            url = row.thumbnailUrl,
            state = row.state,
            label = row.label,
            progress = row.progress,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = row.detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                row.percent?.let { percent ->
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            when (row.state) {
                DownloadState.DOWNLOADING -> LinearProgressIndicator(
                    progress = { row.progress ?: 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                DownloadState.QUEUED,
                DownloadState.INSPECTING,
                DownloadState.POST_PROCESSING,
                -> LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                else -> Unit
            }
            // The facts of the attempt: the quality it was produced with and the day it was
            // made. They are the same in every section of the queue.
            val facts = listOfNotNull(row.quality, row.date).joinToString(" · ")
            if (facts.isNotEmpty()) {
                Text(
                    text = facts,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (reauthServiceFor(download) != null) {
                val isFirstLogin = download.errorMessage == DownloadErrorCode.AUTH_REQUIRED.message ||
                    download.errorMessage == DownloadErrorCode.LOGIN_REQUIRED.message
                TextButton(
                    onClick = onReauth,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                ) {
                    Text(if (isFirstLogin) "Iniciar sesión" else "Iniciar sesión de nuevo")
                }
            }
        }

        if (cancellable) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancelar descarga",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (retryable) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reintentar descarga",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (shareable) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Compartir archivo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Eliminar del historial",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun reauthServiceFor(download: Download): CookieStoreId? {
    if (download.state != DownloadState.FAILED) return null
    val isSessionFailure = DownloadErrorCode.entries.any {
        it.needsSession && it.message == download.errorMessage
    }
    if (!isSessionFailure) return null
    val service = cookieStoreIdFor(download.sourceUrl) ?: return null
    return service.takeIf(WebLoginProviders::isSupported)
}

@Composable
private fun EmptyDownloads(
    filter: DownloadFilter,
    hasQuery: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(url = null, size = 96.dp, corner = 28.dp)
        Text(
            text = when {
                hasQuery -> "Sin descargas coincidentes"
                filter == DownloadFilter.ALL -> "Nada descargado aún"
                filter == DownloadFilter.AUDIO -> "Sin canciones aún"
                else -> "Sin videos aún"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = when {
                hasQuery -> "Prueba otro nombre, artista o limpia la búsqueda."
                filter == DownloadFilter.ALL ->
                    "Las descargas que realices aparecerán aquí, listas para abrir o compartir."
                filter == DownloadFilter.AUDIO ->
                    "Las canciones que descargues aparecerán aquí, listas para reproducir."
                else ->
                    "Los videos que descargues aparecerán aquí, listos para reproducir."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The count under the title, in the words that fit it. */
private fun DownloadsUiState.summary(): String = when (visibleDownloads.size) {
    0 -> when (filter) {
        DownloadFilter.ALL -> "Nada aún"
        DownloadFilter.AUDIO -> "Sin canciones"
        DownloadFilter.VIDEO -> "Sin videos"
    }
    1 -> "1 archivo"
    else -> "${visibleDownloads.size} archivos"
}

/**
 * Hands the file to whichever app the user wants to listen with.
 *
 * MusicLea never plays the file itself: it already lives in the shared collection, and this only
 * points the user's own player at it. The kind of file decides the kind of app, so a video is
 * offered to the gallery and the video players, not to the music ones.
 */
private fun Context.openInPlayer(uriText: String?, outputType: OutputType): Boolean {
    if (uriText == null) return false
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uriText.toUri(), if (outputType == OutputType.VIDEO) "video/*" else "audio/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun Context.shareFile(uriText: String?, outputType: OutputType, title: String): Boolean {
    if (uriText == null) return false
    val uri = uriText.toUri()
    val mimeType = if (outputType == OutputType.VIDEO) "video/*" else "audio/*"
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        startActivity(Intent.createChooser(shareIntent, "Compartir archivo"))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DownloadsScreenPreview() {
    MusicLeaTheme {
        DownloadsScreen(
            state = DownloadsUiState(
                downloads = listOf(
                    Download(
                        id = "a",
                        sourceUrl = "https://www.youtube.com/watch?v=a",
                        sourceId = "a",
                        title = "Sunset Lover",
                        artist = "Petit Biscuit",
                        durationMs = 238_000,
                        thumbnailUrl = null,
                        state = DownloadState.DOWNLOADING,
                        bytesWritten = 1_400_000,
                        destinationUri = null,
                        errorMessage = null,
                        createdAt = 0L,
                    ),
                    Download(
                        id = "b",
                        sourceUrl = "https://www.youtube.com/watch?v=b",
                        sourceId = "b",
                        title = "Intro",
                        artist = "The xx",
                        durationMs = 128_000,
                        thumbnailUrl = null,
                        state = DownloadState.COMPLETED,
                        bytesWritten = 4_100_000,
                        destinationUri = "content://media/external/audio/media/9",
                        errorMessage = null,
                        createdAt = 0L,
                    ),
                ),
                progress = mapOf("a" to 0.62f),
            ),
            onOpen = {},
            onCancel = {},
            onFilterChange = {},
        )
    }
}
