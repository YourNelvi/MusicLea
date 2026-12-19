package com.musiclea.app.data.catalog

import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.PlaylistEntry
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.SubtitleTrack
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class YouTubeMusicCatalogTest {

    @Test
    fun `parseSearchResponse parses items, skips missing id, and dedupes`() {
        val json = """
            {
              "contents": {
                "items": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": {"videoId": "juRFjpB5Ppg"},
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Tití Me Preguntó"}]}}},
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Bad Bunny"}, {"text": " • "}, {"text": "Un Verano Sin Ti"}, {"text": " • "}, {"text": "4:04"}]}}}
                      ],
                      "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "https://thumb/small.jpg"}, {"url": "https://thumb/large.jpg"}]}}}
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": {"videoId": "yi4d7Ubz44o"},
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "I Like It"}]}}},
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Cardi B, Bad Bunny y J Balvin • Invasion of Privacy • 4:14"}]}}}
                      ]
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Missing Id"}]}}}
                      ]
                    }
                  },
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": {"videoId": "juRFjpB5Ppg"},
                      "flexColumns": [
                        {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Duplicate"}]}}}
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val songs = YouTubeMusicCatalog.parseSearchResponse(json)
        assertEquals(2, songs.size)

        assertEquals("juRFjpB5Ppg", songs[0].videoId)
        assertEquals("Tití Me Preguntó", songs[0].title)
        assertEquals("Bad Bunny", songs[0].artists)
        assertEquals("Un Verano Sin Ti", songs[0].album)
        assertEquals(244_000L, songs[0].durationMs)
        assertEquals("https://thumb/large.jpg", songs[0].thumbnailUrl)

        assertEquals("yi4d7Ubz44o", songs[1].videoId)
        assertEquals("Cardi B, Bad Bunny y J Balvin", songs[1].artists)
        assertEquals("Invasion of Privacy", songs[1].album)
        assertEquals(254_000L, songs[1].durationMs)
    }

    @Test
    fun `parseSearchResponse with duration only leaves album null`() {
        val json = """
            {
              "musicResponsiveListItemRenderer": {
                "playlistItemData": {"videoId": "abc123"},
                "flexColumns": [
                  {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Tema"}]}}},
                  {"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": "Artista • 3:17"}]}}}
                ]
              }
            }
        """.trimIndent()

        val songs = YouTubeMusicCatalog.parseSearchResponse(json)
        assertEquals(1, songs.size)
        assertEquals("Artista", songs[0].artists)
        assertNull(songs[0].album)
        assertEquals(197_000L, songs[0].durationMs)
    }

    @Test
    fun `parseSearchResponse returns empty on invalid json`() {
        assertTrue(YouTubeMusicCatalog.parseSearchResponse("{invalid").isEmpty())
    }

    @Test
    fun `searchSongs escapes query and falls back to engine when http returns null`() = runTest {
        var capturedBody = ""
        val engine = FakeListEngine(
            ResolvedPlaylist(
                title = null,
                entries = listOf(
                    PlaylistEntry(1, "vid-1", "https://music.youtube.com/watch?v=vid-1", "Song 1", "Artist 1", 120_000L),
                ),
            ),
        )
        val catalog = YouTubeMusicCatalog(
            engine = engine,
            http = CatalogHttp { _, body, _ ->
                capturedBody = body
                null
            },
        )

        val songs = catalog.searchSongs("hello \"world\"", limit = 5)
        assertTrue(capturedBody.contains("""\"world\""""))
        assertTrue(engine.lastUrl?.startsWith("https://music.youtube.com/search?q=") == true)
        assertEquals(5, engine.lastMaxEntries)
        assertEquals(1, songs.size)
        assertEquals("vid-1", songs[0].videoId)
        assertEquals("https://i.ytimg.com/vi/vid-1/hqdefault.jpg", songs[0].thumbnailUrl)
    }

    @Test
    fun `libraryPlaylists maps entries and drops LL and WL`() = runTest {
        val engine = FakeListEngine(
            ResolvedPlaylist(
                title = null,
                entries = listOf(
                    PlaylistEntry(1, "LL", "url", "Liked", null, null),
                    PlaylistEntry(2, "WL", "url", "Watch Later", null, null),
                    PlaylistEntry(3, "PL123", "url", "Mis Favoritas", null, null),
                    PlaylistEntry(4, "PL123", "url", "Duplicate", null, null),
                ),
            ),
        )
        val catalog = YouTubeMusicCatalog(engine = engine, http = CatalogHttp { _, _, _ -> null })

        val playlists = catalog.libraryPlaylists()
        assertEquals("https://www.youtube.com/feed/playlists", engine.lastUrl)
        assertEquals(1, playlists.size)
        assertEquals("PL123", playlists[0].playlistId)
        assertEquals("Mis Favoritas", playlists[0].title)
        assertEquals("https://music.youtube.com/playlist?list=PL123", playlists[0].url)
    }

    private class FakeListEngine(
        private val playlist: ResolvedPlaylist,
    ) : DownloadEngine {
        var lastUrl: String? = null
        var lastMaxEntries: Int? = null

        override suspend fun listEntries(url: String, maxEntries: Int?): ResolvedPlaylist {
            lastUrl = url
            lastMaxEntries = maxEntries
            return playlist
        }

        override suspend fun resolve(url: String): ResolvedLink = error("unused")
        override suspend fun listSubtitles(url: String): List<SubtitleTrack> = emptyList()
        override suspend fun download(
            url: String,
            destination: File,
            options: DownloadOptions,
            processId: String,
            onProgress: (Float) -> Unit,
        ): DownloadedFile = error("unused")
        override fun cancel(processId: String): Boolean = false
        override fun version(): String? = null
        override suspend fun update(): EngineUpdate = EngineUpdate.AlreadyCurrent
    }
}
