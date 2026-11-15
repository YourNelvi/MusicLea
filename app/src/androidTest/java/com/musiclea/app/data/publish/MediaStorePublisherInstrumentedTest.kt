package com.musiclea.app.data.publish

import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.publish.PublishMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MediaStorePublisherInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun publishesTheFileWhereTheSystemMusicAppsCanReadIt() {
        val publisher = MediaStorePublisher(context)
        val source = File(context.cacheDir, "publisher-test.m4a").apply {
            writeBytes(ByteArray(64) { it.toByte() })
        }
        val downloaded = DownloadedFile(source, "m4a", source.length())

        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = "Publisher Test",
                    artist = "MusicLea",
                    album = "MusicLea",
                    durationMs = 1_000L,
                ),
            ),
        )

        try {
            val projection = arrayOf(
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.IS_MUSIC,
            )
            context.contentResolver.query(uri, projection, null, null, null).use { cursor ->
                assertTrue(cursor!!.moveToFirst())
                assertEquals("Publisher Test.m4a", cursor.getString(0))
                assertEquals("Publisher Test", cursor.getString(1))
                assertEquals("MusicLea", cursor.getString(2))
                assertEquals("MusicLea", cursor.getString(3))
                assertEquals(1_000L, cursor.getLong(4))
                assertEquals(1, cursor.getInt(5))
            }

            // The shared copy exists now, so the private one must be gone.
            assertFalse(source.exists())
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun thePublishedFileKeepsTheBytesThatWereDownloaded() {
        val publisher = MediaStorePublisher(context)
        val bytes = ByteArray(128) { (it * 3).toByte() }
        val source = File(context.cacheDir, "publisher-bytes.mp3").apply { writeBytes(bytes) }
        val downloaded = DownloadedFile(source, "mp3", source.length())

        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(title = "Bytes Test", artist = null, album = null, durationMs = null),
            ),
        )

        try {
            val published = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            assertTrue(bytes.contentEquals(published))
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }
}
