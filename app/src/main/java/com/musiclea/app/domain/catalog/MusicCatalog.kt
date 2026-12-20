package com.musiclea.app.domain.catalog

data class CatalogSong(
    val videoId: String,
    val title: String,
    val artists: String?,
    val album: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
) {
    val url: String get() = "https://music.youtube.com/watch?v=$videoId"
}

enum class CatalogSearchFilter(val label: String) {
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    PLAYLISTS("Playlists"),
}

data class CatalogCollection(
    val id: String,
    val title: String,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val url: String,
)

data class CatalogPlaylist(
    val playlistId: String,
    val title: String,
) {
    val url: String get() = "https://music.youtube.com/playlist?list=$playlistId"
}

interface MusicCatalog {
    suspend fun searchSongs(query: String, limit: Int = 20): List<CatalogSong>
    suspend fun searchAlbums(query: String, limit: Int = 20): List<CatalogCollection> = emptyList()
    suspend fun searchPlaylists(query: String, limit: Int = 20): List<CatalogCollection> = emptyList()
    suspend fun libraryPlaylists(): List<CatalogPlaylist>
}

const val LIKED_MUSIC_URL = "https://music.youtube.com/playlist?list=LM"
