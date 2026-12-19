package com.musiclea.app.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.SubtitleTrack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RealMusicCatalogDeviceTest {

    @Test
    fun innertubeSearchReturnsSongsOnDevice() = runBlocking {
        val throwingEngine = object : DownloadEngine {
            override suspend fun listEntries(url: String, maxEntries: Int?): ResolvedPlaylist =
                error("Fallback engine should not be needed")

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

        val songs = YouTubeMusicCatalog(engine = throwingEngine)
            .searchSongs("bad bunny titi me pregunto")

        assertTrue("Expected InnerTube search results on device", songs.isNotEmpty())
        assertTrue(songs.first().videoId.isNotBlank())
        assertTrue(songs.first().title.isNotBlank())
        assertTrue(songs.any { !it.artists.isNullOrBlank() })
    }
}
