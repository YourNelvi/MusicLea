package com.musiclea.app.data.catalog

import com.musiclea.app.data.lyrics.SimpleJson
import com.musiclea.app.domain.catalog.CatalogCollection
import com.musiclea.app.domain.catalog.CatalogPlaylist
import com.musiclea.app.domain.catalog.CatalogSong
import com.musiclea.app.domain.catalog.MusicCatalog
import com.musiclea.app.domain.engine.DownloadEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

fun interface CatalogHttp {
    fun postJson(url: String, body: String, headers: Map<String, String>): String?
}

class UrlConnectionCatalogHttp : CatalogHttp {
    override fun postJson(url: String, body: String, headers: Map<String, String>): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        private const val TIMEOUT_MS = 10_000
    }
}

class YouTubeMusicCatalog(
    private val engine: DownloadEngine,
    private val http: CatalogHttp = UrlConnectionCatalogHttp(),
) : MusicCatalog {

    override suspend fun searchSongs(query: String, limit: Int): List<CatalogSong> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || limit <= 0) return emptyList()

        return withContext(Dispatchers.IO) {
            val body = buildSearchBody(cleanQuery)
            val response = http.postJson(
                url = INNERTUBE_SEARCH_URL,
                body = body,
                headers = INNERTUBE_HEADERS,
            )
            val parsed = response?.let(::parseSearchResponse).orEmpty()
            if (parsed.isNotEmpty()) {
                return@withContext parsed.take(limit)
            }

            val encoded = URLEncoder.encode(cleanQuery, Charsets.UTF_8.name())
            val fallback = engine.listEntries(
                url = "https://music.youtube.com/search?q=$encoded#songs",
                maxEntries = limit,
            )
            fallback.entries
                .asSequence()
                .filter { it.sourceId.isNotBlank() }
                .distinctBy { it.sourceId }
                .take(limit)
                .map { entry ->
                    CatalogSong(
                        videoId = entry.sourceId,
                        title = entry.title,
                        artists = entry.artist,
                        album = null,
                        durationMs = entry.durationMs,
                        thumbnailUrl = "https://i.ytimg.com/vi/${entry.sourceId}/hqdefault.jpg",
                    )
                }
                .toList()
        }
    }

    override suspend fun searchAlbums(query: String, limit: Int): List<CatalogCollection> =
        searchCollections(query, limit, ALBUMS_PARAMS, isAlbum = true)

    override suspend fun searchPlaylists(query: String, limit: Int): List<CatalogCollection> =
        searchCollections(query, limit, PLAYLISTS_PARAMS, isAlbum = false)

    private suspend fun searchCollections(
        query: String,
        limit: Int,
        params: String,
        isAlbum: Boolean,
    ): List<CatalogCollection> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || limit <= 0) return emptyList()
        return withContext(Dispatchers.IO) {
            val response = http.postJson(
                url = INNERTUBE_SEARCH_URL,
                body = buildSearchBody(cleanQuery, params),
                headers = INNERTUBE_HEADERS,
            ) ?: return@withContext emptyList()
            parseCollectionSearchResponse(response, isAlbum).take(limit)
        }
    }

    override suspend fun libraryPlaylists(): List<CatalogPlaylist> =
        engine.listEntries(FEED_PLAYLISTS_URL, PLAYLIST_LIMIT)
            .entries
            .asSequence()
            .filter { it.sourceId.isNotBlank() && it.sourceId !in EXCLUDED_PLAYLIST_IDS }
            .distinctBy { it.sourceId }
            .map { entry ->
                CatalogPlaylist(
                    playlistId = entry.sourceId,
                    title = entry.title,
                )
            }
            .toList()

    private fun buildSearchBody(query: String, params: String = SONGS_PARAMS): String =
        """{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20241211.01.00","hl":"es","gl":"US"}},"query":${jsonString(query)},"params":"$params"}"""

    companion object {
        private const val INNERTUBE_SEARCH_URL =
            "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val FEED_PLAYLISTS_URL = "https://www.youtube.com/feed/playlists"
        private const val SONGS_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        private const val ALBUMS_PARAMS = "EgWKAQIYAWoKEAkQBRAKEAMQBA=="
        private const val PLAYLISTS_PARAMS = "EgeKAQQoAEABagoQAxAEEAkQBRAK"
        private const val PLAYLIST_LIMIT = 100
        private val EXCLUDED_PLAYLIST_IDS = setOf("LL", "WL")
        private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
        private val INNERTUBE_HEADERS = mapOf(
            "Content-Type" to "application/json",
            "User-Agent" to "Mozilla/5.0",
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/",
        )

        internal fun jsonString(value: String): String = buildString(value.length + 2) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\b' -> append("\\b")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) {
                        append("\\u")
                        append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
            append('"')
        }

        internal fun parseSearchResponse(json: String): List<CatalogSong> = runCatching {
            val root = SimpleJson.parse(json) ?: return@runCatching emptyList()
            val renderers = mutableListOf<Map<String, Any?>>()
            collectRenderers(root, renderers)

            val seen = mutableSetOf<String>()
            buildList {
                for (renderer in renderers) {
                    val song = parseRenderer(renderer) ?: continue
                    if (seen.add(song.videoId)) {
                        add(song)
                    }
                }
            }
        }.getOrDefault(emptyList())

        internal fun parseCollectionSearchResponse(
            json: String,
            isAlbum: Boolean,
        ): List<CatalogCollection> = runCatching {
            val root = SimpleJson.parse(json) ?: return@runCatching emptyList()
            val renderers = mutableListOf<Map<String, Any?>>()
            collectRenderers(root, renderers)

            val seen = mutableSetOf<String>()
            buildList {
                for (renderer in renderers) {
                    val item = parseCollectionRenderer(renderer, isAlbum) ?: continue
                    if (seen.add(item.id)) {
                        add(item)
                    }
                }
            }
        }.getOrDefault(emptyList())

        @Suppress("UNCHECKED_CAST")
        private fun parseCollectionRenderer(
            renderer: Map<String, Any?>,
            isAlbum: Boolean,
        ): CatalogCollection? {
            val flexColumns = renderer["flexColumns"] as? List<*> ?: return null
            val nav = renderer["navigationEndpoint"] as? Map<String, Any?> ?: return null
            val browse = nav["browseEndpoint"] as? Map<String, Any?> ?: return null
            val browseId = (browse["browseId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
            val title = extractColumnText(flexColumns.getOrNull(0))?.takeIf { it.isNotBlank() }
                ?: return null
            val subtitle = extractColumnText(flexColumns.getOrNull(1))
            val thumbnailUrl = extractThumbnailUrl(renderer)
            val url = if (isAlbum || !browseId.startsWith("VL")) {
                "https://music.youtube.com/browse/$browseId"
            } else {
                "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
            }
            return CatalogCollection(
                id = browseId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumbnailUrl,
                url = url,
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun collectRenderers(node: Any?, out: MutableList<Map<String, Any?>>) {
            when (node) {
                is Map<*, *> -> {
                    val renderer = node["musicResponsiveListItemRenderer"] as? Map<String, Any?>
                    if (renderer != null) {
                        out.add(renderer)
                    }
                    for (value in node.values) {
                        collectRenderers(value, out)
                    }
                }
                is List<*> -> {
                    for (item in node) {
                        collectRenderers(item, out)
                    }
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseRenderer(renderer: Map<String, Any?>): CatalogSong? {
            val flexColumns = renderer["flexColumns"] as? List<*> ?: return null
            val videoId = extractVideoId(renderer, flexColumns) ?: return null
            val title = extractColumnText(flexColumns.getOrNull(0))?.takeIf { it.isNotBlank() }
                ?: return null

            val subtitleRaw = extractColumnText(flexColumns.getOrNull(1))
            val parts = subtitleRaw
                ?.split(" • ")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
                .toMutableList()

            val durationMs = if (parts.isNotEmpty() && DURATION_REGEX.matches(parts.last())) {
                parseDurationMs(parts.removeAt(parts.lastIndex))
            } else {
                null
            }

            val artists = parts.getOrNull(0)
            val album = parts.getOrNull(1)
            val thumbnailUrl = extractThumbnailUrl(renderer)

            return CatalogSong(
                videoId = videoId,
                title = title,
                artists = artists,
                album = album,
                durationMs = durationMs,
                thumbnailUrl = thumbnailUrl,
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun extractVideoId(
            renderer: Map<String, Any?>,
            flexColumns: List<*>,
        ): String? {
            val playlistData = renderer["playlistItemData"] as? Map<String, Any?>
            val directId = (playlistData?.get("videoId") as? String)?.trim()
            if (!directId.isNullOrEmpty()) return directId

            val firstCol = flexColumns.getOrNull(0) as? Map<String, Any?> ?: return null
            val colRenderer = firstCol["musicResponsiveListItemFlexColumnRenderer"] as? Map<String, Any?>
                ?: return null
            val text = colRenderer["text"] as? Map<String, Any?> ?: return null
            val runs = text["runs"] as? List<*> ?: return null
            val firstRun = runs.firstOrNull() as? Map<String, Any?> ?: return null
            val nav = firstRun["navigationEndpoint"] as? Map<String, Any?> ?: return null
            val watch = nav["watchEndpoint"] as? Map<String, Any?> ?: return null
            return (watch["videoId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }

        @Suppress("UNCHECKED_CAST")
        private fun extractColumnText(column: Any?): String? {
            val colMap = column as? Map<String, Any?> ?: return null
            val colRenderer = colMap["musicResponsiveListItemFlexColumnRenderer"] as? Map<String, Any?>
                ?: return null
            val textMap = colRenderer["text"] as? Map<String, Any?> ?: return null
            val runs = textMap["runs"] as? List<*> ?: return null
            val joined = buildString {
                for (run in runs) {
                    val runMap = run as? Map<String, Any?> ?: continue
                    val text = runMap["text"] as? String ?: continue
                    append(text)
                }
            }.trim()
            return joined.takeIf { it.isNotEmpty() }
        }

        @Suppress("UNCHECKED_CAST")
        private fun extractThumbnailUrl(renderer: Map<String, Any?>): String? {
            val thumb = renderer["thumbnail"] as? Map<String, Any?> ?: return null
            val musicThumb = thumb["musicThumbnailRenderer"] as? Map<String, Any?> ?: return null
            val innerThumb = musicThumb["thumbnail"] as? Map<String, Any?> ?: return null
            val thumbnails = innerThumb["thumbnails"] as? List<*> ?: return null
            val last = thumbnails.lastOrNull() as? Map<String, Any?> ?: return null
            return (last["url"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }

        private fun parseDurationMs(text: String): Long? {
            val segments = text.split(':').mapNotNull { it.toLongOrNull() }
            val totalSeconds = when (segments.size) {
                2 -> segments[0] * 60L + segments[1]
                3 -> segments[0] * 3600L + segments[1] * 60L + segments[2]
                else -> return null
            }
            return totalSeconds * 1_000L
        }
    }
}
