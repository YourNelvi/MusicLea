package com.musiclea.app.data.engine

import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.data.publish.MediaStorePublisher
import com.musiclea.app.data.publish.displayName
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.publish.PublishMetadata
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Downloads one real track from a real source, on a real device.
 *
 * This is the check no fake can replace: the bundled engine has to reach the source, hand back a
 * playable file and leave it where every other music app can read it. A red run here usually
 * means the source changed and the engine needs the update offered in Settings, which is exactly
 * the signal the update path exists for.
 */
@RunWith(AndroidJUnit4::class)
class RealDownloadDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun downloadsOneRealTrackAndPublishesIt() = runBlocking {
        val engine = YtDlpDownloadEngine(context)
        val resolved = engine.resolve(URL)

        assertTrue("the source reported no title", resolved.title.isNotBlank())

        val directory = File(context.cacheDir, "real-download").apply { deleteRecursively() }
        val progress = mutableListOf<Float>()
        val downloaded = engine.download(
            url = URL,
            destination = directory,
            options = DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.BEST),
            processId = "real-download-test",
        ) { progress.add(it) }

        assertTrue("the engine wrote no bytes", downloaded.bytes > 0)
        assertTrue("the engine reported no progress", progress.isNotEmpty())
        assertTrue("the file is missing", downloaded.file.isFile)

        val publisher = MediaStorePublisher(context)
        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = resolved.title,
                    artist = resolved.artist,
                    album = "MusicLea",
                    durationMs = resolved.durationMs,
                ),
            ),
        )

        val expectedName = displayName(resolved.title, downloaded.extension)

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE,
                ),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                arrayOf(expectedName),
                null,
            ).use { cursor ->
                assertTrue("the system media collection does not list the download", cursor!!.moveToFirst())
                assertEquals(expectedName, cursor.getString(0))
                assertEquals(downloaded.bytes, cursor.getLong(4))
            }

            assertFalse("the private copy was left behind", downloaded.file.exists())
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    private companion object {
        /** A short, long lived video: the first one ever uploaded to the source. */
        const val URL = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
    }
}
