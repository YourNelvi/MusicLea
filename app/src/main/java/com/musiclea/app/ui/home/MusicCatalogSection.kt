package com.musiclea.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.catalog.CatalogCollection
import com.musiclea.app.domain.catalog.CatalogPlaylist
import com.musiclea.app.domain.catalog.CatalogSearchFilter
import com.musiclea.app.domain.catalog.CatalogSong
import com.musiclea.app.domain.catalog.LIKED_MUSIC_URL
import com.musiclea.app.ui.components.Artwork
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.GlassContainer
import com.musiclea.app.ui.components.GlassMainShape
import com.musiclea.app.ui.components.TonalRow
import com.musiclea.app.ui.downloads.formatDuration
import com.musiclea.app.ui.navigation.MusicLeaIcons

enum class AudioSource(val label: String) {
    LINK("Enlace"),
    CATALOG("Catálogo"),
}

@Composable
fun MusicCatalogSection(
    state: MusicCatalogUiState,
    onTabChange: (CatalogTab) -> Unit,
    onSearchFilterChange: (CatalogSearchFilter) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onDownloadSong: (CatalogSong) -> Unit,
    onLoadPlaylists: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogTab.entries.forEach { tab ->
                GlassChoice(
                    label = tab.label,
                    selected = state.tab == tab,
                    onClick = { onTabChange(tab) },
                )
            }
        }

        when (state.tab) {
            CatalogTab.SEARCH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogSearchFilter.entries.forEach { filter ->
                        GlassChoice(
                            label = filter.label,
                            selected = state.searchFilter == filter,
                            onClick = { onSearchFilterChange(filter) },
                        )
                    }
                }

                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    label = { Text("Canción, álbum o artista") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = onSearch,
                    enabled = state.query.isNotBlank() && !state.searching,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Buscar")
                }

                if (state.searching) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Buscando en YouTube Music…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                state.searchError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                state.results.forEach { song ->
                    CatalogSongRow(
                        song = song,
                        queued = song.videoId in state.queuedIds,
                        onDownload = { onDownloadSong(song) },
                    )
                }

                state.collectionResults.forEach { collection ->
                    CatalogCollectionRow(
                        collection = collection,
                        onOpen = { onOpenPlaylist(collection.url) },
                    )
                }

                state.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            CatalogTab.LIBRARY -> {
                if (!state.hasSession) {
                    GlassContainer(
                        modifier = Modifier.fillMaxWidth(),
                        shape = GlassMainShape,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Inicia sesión en YouTube Music para ver las canciones que te gustan y tus playlists.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onLogin,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Iniciar sesión en YouTube Music")
                            }
                        }
                    }
                } else {
                    LaunchedEffect(state.hasSession) {
                        if (state.playlists.isEmpty()) {
                            onLoadPlaylists()
                        }
                    }

                    TonalRow(onClick = { onOpenPlaylist(LIKED_MUSIC_URL) }) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Canciones que me gustan",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Abrir lista para descargar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Mis playlists",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onLoadPlaylists,
                            enabled = !state.loadingPlaylists,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Actualizar playlists",
                            )
                        }
                    }

                    if (state.loadingPlaylists) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Cargando playlists…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    state.libraryError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    state.playlists.forEach { playlist ->
                        CatalogPlaylistRow(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.url) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSongRow(
    song: CatalogSong,
    queued: Boolean,
    onDownload: () -> Unit,
) {
    TonalRow(onClick = onDownload) {
        Artwork(
            url = song.thumbnailUrl,
            size = 52.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                song.artists?.takeIf { it.isNotBlank() },
                song.album?.takeIf { it.isNotBlank() },
                song.durationMs?.let(::formatDuration),
            ).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (queued) {
            Text(
                text = "En cola",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            IconButton(onClick = onDownload) {
                Icon(
                    imageVector = MusicLeaIcons.Download,
                    contentDescription = "Descargar",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun CatalogCollectionRow(
    collection: CatalogCollection,
    onOpen: () -> Unit,
) {
    TonalRow(onClick = onOpen) {
        Artwork(
            url = collection.thumbnailUrl,
            size = 52.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = collection.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            collection.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "Abrir",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun CatalogPlaylistRow(
    playlist: CatalogPlaylist,
    onClick: () -> Unit,
) {
    TonalRow(onClick = onClick) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Playlist",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
