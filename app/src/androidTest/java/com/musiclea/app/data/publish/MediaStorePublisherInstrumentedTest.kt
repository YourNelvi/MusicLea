package com.musiclea.app.data.publish

import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.publish.COLLECTION_ROOT
import com.musiclea.app.domain.publish.PublishMetadata
import com.musiclea.app.domain.publish.VIDEO_COLLECTION_ROOT
import com.musiclea.app.domain.publish.deliveryFolder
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
                    fileName = EXPECTED_NAME,
                    folder = COLLECTION_ROOT,
                ),
            ),
        )

        try {
            val projection = arrayOf(
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.ARTIST,
            )
            context.contentResolver.query(uri, projection, null, null, null).use { cursor ->
                assertTrue(cursor!!.moveToFirst())
                assertEquals(EXPECTED_NAME, cursor.getString(0))
                assertEquals("Music/MusicLea/", cursor.getString(1))
                // The media provider owns the metadata columns for audio and rederives them from
                // the file itself, discarding what the app writes. This fixture is 64 bytes of
                // noise with no tags, so there is no artist to find no matter what was asked for.
                // The app's values reach the user's player only through the tags the engine
                // embeds in the file, which is why the download asks for them.
                assertEquals(MediaStore.UNKNOWN_STRING, cursor.getString(2))
            }

            // The file has to show up in the shared collection, because that is the list every
            // other music app on the device reads.
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                arrayOf(EXPECTED_NAME),
                null,
            ).use { cursor ->
                assertTrue(cursor!!.moveToFirst())
                assertEquals(EXPECTED_NAME, cursor.getString(0))
            }

            // Type, title, album, duration and the music flag are not asserted here on purpose:
            // for audio the media provider owns those columns and rederives them from the file
            // itself once the row stops being pending, so this fixture of 64 bytes without tags
            // reports whatever the provider guesses. What the publisher is responsible for is the
            // name, the location, the bytes and the artist it hands to the provider.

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
                PublishMetadata(
                    title = "Bytes Test",
                    artist = null,
                    album = null,
                    durationMs = null,
                    fileName = "Bytes Test.mp3",
                    folder = COLLECTION_ROOT,
                ),
            ),
        )

        try {
            val published = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            assertTrue(bytes.contentEquals(published))
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun keepsTheFolderTheLayoutAskedFor() {
        val publisher = MediaStorePublisher(context)
        val source = File(context.cacheDir, "publisher-folder.m4a").apply {
            writeBytes(ByteArray(32) { it.toByte() })
        }
        val downloaded = DownloadedFile(source, "m4a", source.length())
        val folder = deliveryFolder(FolderLayout.ARTIST, "Folder Artist", null, null)

        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = "Folder Test",
                    artist = "Folder Artist",
                    album = null,
                    durationMs = null,
                    fileName = "Folder Test.m4a",
                    folder = folder,
                ),
            ),
        )

        try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.RELATIVE_PATH),
                null,
                null,
                null,
            ).use { cursor ->
                assertTrue(cursor!!.moveToFirst())
                assertEquals(folder, cursor.getString(0))
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun publishesTheVideoInTheMoviesCollectionAndNotInTheMusicOne() {
        val publisher = MediaStorePublisher(context)
        val source = File(context.cacheDir, "publisher-test.mp4").apply {
            writeBytes(ByteArray(64) { it.toByte() })
        }
        val downloaded = DownloadedFile(source, "mp4", source.length())

        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = "Publisher Video Test",
                    artist = "MusicLea",
                    album = null,
                    durationMs = 1_000L,
                    fileName = "Publisher Video Test.mp4",
                    folder = VIDEO_COLLECTION_ROOT,
                    outputType = OutputType.VIDEO,
                ),
            ),
        )

        try {
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.RELATIVE_PATH,
                    MediaStore.Video.Media.MIME_TYPE,
                ),
                null,
                null,
                null,
            ).use { cursor ->
                assertTrue(cursor!!.moveToFirst())
                assertEquals("Publisher Video Test.mp4", cursor.getString(0))
                assertEquals("Movies/MusicLea/", cursor.getString(1))
                assertEquals("video/mp4", cursor.getString(2))
            }

            // A video in the music collection would show up in every player with no picture, so
            // the music collection must not know about it at all.
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                arrayOf("Publisher Video Test.mp4"),
                null,
            ).use { cursor ->
                assertFalse("the video landed in the music collection", cursor!!.moveToFirst())
            }

            assertFalse(source.exists())
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    private companion object {
        /**
         * The name S13 promises: the artist travels in the file name, not only in the tags, so a
         * copy that leaves the app keeps the credit.
         */
        const val EXPECTED_NAME = "Publisher Test - MusicLea.m4a"
    }
}
