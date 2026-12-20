package com.musiclea.app.data.lyrics

import com.musiclea.app.domain.lyrics.LyricsProvider
import com.musiclea.app.domain.lyrics.LyricsResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Queries the public LRCLIB API (`lrclib.net`) for synced (`.lrc`) and plain lyrics.
 *
 * Uses `/api/get` when artist and duration are known, falling back to `/api/search` when no
 * exact match is found. Network errors return `null` so a missing lyric never fails a download.
 */
class LrcLibClient(
    private val baseUrl: String = DEFAULT_BASE_URL,
) : LyricsProvider {

    override suspend fun fetchLyrics(
        title: String,
        artist: String?,
        durationMs: Long,
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext null
        val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
        val durationSec = (durationMs / 1000L).takeIf { it > 0L }

        if (cleanArtist != null && durationSec != null) {
            val exactUrl = buildString {
                append(baseUrl)
                append("/api/get?track_name=")
                append(encode(cleanTitle))
                append("&artist_name=")
                append(encode(cleanArtist))
                append("&duration=")
                append(durationSec)
            }
            val exactBody = getJson(exactUrl)
            if (exactBody != null) {
                parseGetResponse(exactBody)?.let { return@withContext it }
            }
        }

        val searchUrl = buildString {
            append(baseUrl)
            append("/api/search?track_name=")
            append(encode(cleanTitle))
            if (cleanArtist != null) {
                append("&artist_name=")
                append(encode(cleanArtist))
            }
        }
        val searchBody = getJson(searchUrl) ?: return@withContext null
        parseSearchResponse(searchBody, durationSec)
    }

    override suspend fun searchLyricsCandidates(
        title: String,
        artist: String?,
        durationMs: Long,
    ): List<LyricsResult> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext emptyList()
        val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
        val durationSec = (durationMs / 1000L).takeIf { it > 0L }

        val exactMatch = if (cleanArtist != null && durationSec != null) {
            val exactUrl = buildString {
                append(baseUrl)
                append("/api/get?track_name=")
                append(encode(cleanTitle))
                append("&artist_name=")
                append(encode(cleanArtist))
                append("&duration=")
                append(durationSec)
            }
            getJson(exactUrl)?.let(::parseGetResponse)
        } else {
            null
        }

        val searchUrl = buildString {
            append(baseUrl)
            append("/api/search?track_name=")
            append(encode(cleanTitle))
            if (cleanArtist != null) {
                append("&artist_name=")
                append(encode(cleanArtist))
            }
        }
        val searchCandidates = getJson(searchUrl)
            ?.let { parseSearchCandidates(it, durationSec) }
            .orEmpty()

        buildList {
            if (exactMatch != null) add(exactMatch)
            for (candidate in searchCandidates) {
                val duplicate = any { existing ->
                    (existing.id != null && existing.id == candidate.id) ||
                        (existing.trackName == candidate.trackName &&
                            existing.artistName == candidate.artistName &&
                            existing.durationSec == candidate.durationSec &&
                            existing.syncedLyrics == candidate.syncedLyrics &&
                            existing.plainLyrics == candidate.plainLyrics)
                }
                if (!duplicate) add(candidate)
            }
        }
    }

    private fun getJson(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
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

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        private const val DEFAULT_BASE_URL = "https://lrclib.net"
        private const val TIMEOUT_MS = 8_000
        private const val USER_AGENT = "SoundReel/1.2 (https://github.com/YourNelvi/MusicLea)"

        internal fun parseGetResponse(json: String): LyricsResult? =
            runCatching {
                @Suppress("UNCHECKED_CAST")
                val map = SimpleJson.parse(json) as? Map<String, Any?> ?: return@runCatching null
                parseEntry(map)
            }.getOrNull()

        internal fun parseSearchResponse(
            json: String,
            targetDurationSec: Long? = null,
        ): LyricsResult? = parseSearchCandidates(json, targetDurationSec).firstOrNull()

        internal fun parseSearchCandidates(
            json: String,
            targetDurationSec: Long? = null,
        ): List<LyricsResult> = runCatching {
            val array = SimpleJson.parse(json) as? List<*> ?: return@runCatching emptyList()
            val candidates = buildList {
                for (item in array) {
                    @Suppress("UNCHECKED_CAST")
                    val obj = item as? Map<String, Any?> ?: continue
                    val entry = parseEntry(obj) ?: continue
                    val duration = (obj["duration"] as? Number)?.toLong() ?: -1L
                    add(entry to duration)
                }
            }
            if (candidates.isEmpty()) return@runCatching emptyList()
            if (targetDurationSec != null && targetDurationSec > 0L) {
                candidates
                    .sortedBy { (_, dur) ->
                        if (dur > 0L) abs(dur - targetDurationSec) else Long.MAX_VALUE / 2
                    }
                    .map { it.first }
            } else {
                candidates.map { it.first }
            }
        }.getOrDefault(emptyList())

        private fun parseEntry(obj: Map<String, Any?>): LyricsResult? {
            if (obj["instrumental"] as? Boolean == true) return null
            val synced = (obj["syncedLyrics"] as? String)?.takeIf { it.isNotBlank() }
            val plain = (obj["plainLyrics"] as? String)?.takeIf { it.isNotBlank() }
            if (synced == null && plain == null) return null
            return LyricsResult(
                trackName = (obj["trackName"] as? String).orEmpty(),
                artistName = (obj["artistName"] as? String)?.takeIf { it.isNotBlank() },
                syncedLyrics = synced,
                plainLyrics = plain,
                id = (obj["id"] as? Number)?.toLong(),
                albumName = (obj["albumName"] as? String)?.takeIf { it.isNotBlank() },
                durationSec = (obj["duration"] as? Number)?.toLong()?.takeIf { it > 0L },
            )
        }
    }
}

internal class SimpleJson(private val text: String) {
    private var index = 0

    private fun parseValue(): Any? {
        skipWhitespace()
        if (index >= text.length) error("Unexpected end")
        return when (text[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        index++ // '{'
        val map = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (index < text.length && text[index] == '}') {
            index++
            return map
        }
        while (index < text.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            if (index >= text.length || text[index] != ':') error("Expected ':'")
            index++
            map[key] = parseValue()
            skipWhitespace()
            when {
                index < text.length && text[index] == ',' -> index++
                index < text.length && text[index] == '}' -> {
                    index++
                    return map
                }
                else -> error("Expected ',' or '}'")
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        index++ // '['
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (index < text.length && text[index] == ']') {
            index++
            return list
        }
        while (index < text.length) {
            list.add(parseValue())
            skipWhitespace()
            when {
                index < text.length && text[index] == ',' -> index++
                index < text.length && text[index] == ']' -> {
                    index++
                    return list
                }
                else -> error("Expected ',' or ']'")
            }
        }
        return list
    }

    private fun parseString(): String {
        if (text[index] != '"') error("Expected '\"'")
        index++
        val sb = StringBuilder()
        while (index < text.length) {
            val ch = text[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= text.length) error("Unterminated escape")
                    when (val esc = text[index++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = text.substring(index, index + 4)
                            index += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("Unterminated string")
    }

    private fun parseBoolean(): Boolean =
        if (text.startsWith("true", index)) {
            index += 4
            true
        } else if (text.startsWith("false", index)) {
            index += 5
            false
        } else {
            error("Invalid boolean")
        }

    private fun parseNull(): Any? {
        if (text.startsWith("null", index)) {
            index += 4
            return null
        }
        error("Invalid null")
    }

    private fun parseNumber(): Number {
        val start = index
        while (index < text.length && text[index] in "-0123456789.eE+") {
            index++
        }
        val raw = text.substring(start, index)
        return raw.toLongOrNull() ?: raw.toDouble()
    }

    private fun skipWhitespace() {
        while (index < text.length && text[index].isWhitespace()) {
            index++
        }
    }

    companion object {
        fun parse(json: String): Any? = SimpleJson(json).parseValue()
    }
}
