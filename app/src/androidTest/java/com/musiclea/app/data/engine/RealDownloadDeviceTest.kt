package com.musiclea.app.data.engine

import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.data.publish.MediaStorePublisher
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.publish.COLLECTION_ROOT
import com.musiclea.app.domain.publish.PublishMetadata
import com.musiclea.app.domain.publish.deliveryName
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Downloads real tracks from a real source, on a real device.
 *
 * This is the check no fake can replace: the bundled engine has to reach the source, hand back a
 * playable file and leave it where every other music app can read it. A red run here usually
 * means the source changed and the engine needs the update offered in Settings, which is exactly
 * the signal the update path exists for.
 *
 * The source itself sometimes answers a network it does not trust with a bot check. That is an
 * authentication demand no engine change can satisfy, so it skips the run with the reason instead
 * of turning red; every other engine failure still fails.
 */
@RunWith(AndroidJUnit4::class)
class RealDownloadDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * A store rooted in a scratch directory, so these runs ask the source anonymously.
     *
     * It must not point at the app's own `filesDir/cookies`: on a device where a jar was
     * imported, that would silently run the download with credentials while this comment claims
     * the anonymous path.
     */
    private fun cookieStore(): FileCookieStore =
        FileCookieStore(File(context.cacheDir, "device-test-cookies"))

    /**
     * The link this run downloads.
     *
     * Defaults to the first video ever uploaded, so a plain suite run is deterministic. Passing
     * `realDownloadUrl` in the instrumentation arguments points the same checks at any other
     * track without editing the test.
     */
    private val url: String
        get() = InstrumentationRegistry.getArguments()
            .getString(URL_ARGUMENT)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_URL

    @Test
    fun downloadsOneRealTrackAndPublishesIt() = runBlocking {
        val engine = YtDlpDownloadEngine(context, cookieStore())
        val resolved = refusingAtSourceIsSkip { engine.resolve(url) }.singleTrackOrFail()

        assertTrue("the source reported no title", resolved.title.isNotBlank())

        val directory = File(context.cacheDir, "real-download").apply { deleteRecursively() }
        val progress = mutableListOf<Float>()
        val downloaded = refusingAtSourceIsSkip {
            engine.download(
                url = url,
                destination = directory,
                options = DownloadOptions(format = AudioFormat.OPUS, quality = AudioQuality.AUTO),
                processId = "real-download-test",
            ) { progress.add(it) }
        }

        assertTrue("the engine wrote no bytes", downloaded.bytes > 0)
        assertTrue("the engine reported no progress", progress.isNotEmpty())
        assertTrue("the file is missing", downloaded.file.isFile)
        // The tag key lives in the container header, so its bytes prove the artwork travelled
        // inside the file instead of being fetched later, when the cover would be gone.
        assertTrue(
            "the downloaded file carries no cover art",
            downloaded.file.readBytes().toString(Charsets.ISO_8859_1)
                .contains("METADATA_BLOCK_PICTURE"),
        )

        val publisher = MediaStorePublisher(context)
        val expectedName = deliveryName(
            pattern = NamePattern.TITLE_ARTIST,
            title = resolved.title,
            artist = resolved.artist,
            trackNumber = null,
            extension = downloaded.extension,
        )
        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = resolved.title,
                    artist = resolved.artist,
                    album = "MusicLea",
                    durationMs = resolved.durationMs,
                    fileName = expectedName,
                    folder = COLLECTION_ROOT,
                ),
            ),
        )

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

    /**
     * Proves the M4A choice delivers an audio container even when the source only muxes audio
     * into a video. Until this slice, M4A skipped extraction, so a `best` fallback could publish
     * a video file into the music collection.
     */
    @Test
    fun downloadsOneRealTrackAsM4aAndPublishesIt() = runBlocking {
        val engine = YtDlpDownloadEngine(context, cookieStore())
        val resolved = refusingAtSourceIsSkip { engine.resolve(url) }.singleTrackOrFail()

        val directory = File(context.cacheDir, "real-download-m4a").apply { deleteRecursively() }
        val downloaded = refusingAtSourceIsSkip {
            engine.download(
                url = url,
                destination = directory,
                options = DownloadOptions(format = AudioFormat.M4A, quality = AudioQuality.AUTO),
                processId = "real-download-m4a-test",
            ) { }
        }

        assertEquals("the delivered file is not the requested audio container", "m4a", downloaded.extension)
        assertTrue("the engine wrote no bytes", downloaded.bytes > 0)
        assertTrue("the file is missing", downloaded.file.isFile)

        val publisher = MediaStorePublisher(context)
        val expectedName = deliveryName(
            pattern = NamePattern.TITLE_ARTIST,
            title = resolved.title,
            artist = resolved.artist,
            trackNumber = null,
            extension = downloaded.extension,
        )
        val uri = Uri.parse(
            publisher.publish(
                downloaded,
                PublishMetadata(
                    title = resolved.title,
                    artist = resolved.artist,
                    album = "MusicLea",
                    durationMs = resolved.durationMs,
                    fileName = expectedName,
                    folder = COLLECTION_ROOT,
                ),
            ),
        )

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                arrayOf(expectedName),
                null,
            ).use { cursor ->
                assertTrue("the system media collection does not list the download", cursor!!.moveToFirst())
                assertEquals(expectedName, cursor.getString(0))
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    /** The single song the link names, or a failed assumption when it is not one. */
    private fun ResolvedLink.singleTrackOrFail(): ResolvedSource =
        (this as? ResolvedLink.Track)?.source
            ?: throw AssertionError("the link is not a single song")

    /**
     * Runs a step that depends on the source.
     *
     * A bot check is the source asking for a signed-in session, which no engine change can
     * provide, so it skips the run with the reason. Any other engine error still fails, and it
     * fails with the engine's own line: the short sentence alone never says what the source
     * actually answered.
     */
    private suspend fun <T> refusingAtSourceIsSkip(step: suspend () -> T): T =
        try {
            step()
        } catch (error: DownloadEngineException) {
            // The engine reports the whole standard error stream; the first lines carry the real
            // reason and the last one only repeats it.
            val engineText = error.cause?.message?.takeIf { it.isNotBlank() } ?: error.detail.orEmpty()
            val detail = engineText
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(12)
                .joinToString(" | ")
                .take(900)
                .ifEmpty { error.message.orEmpty() }
            assumeFalse(
                "The source refused the request: $detail",
                SOURCE_REFUSALS.any { detail.contains(it, ignoreCase = true) },
            )
            throw AssertionError(
                "the engine could not read the source: " +
                    "${error.code?.message ?: "unknown failure"} - $detail",
                error,
            )
        }

    private companion object {
        /** A short, long lived video: the first one ever uploaded to the source. */
        const val DEFAULT_URL = "https://www.youtube.com/watch?v=jNQXAC9IVRw"

        /** Instrumentation argument that points the run at another link. */
        const val URL_ARGUMENT = "realDownloadUrl"

        /**
         * Answers the source gives to a network it will not serve without a signed-in session.
         * The apostrophe in the bot check is typographic on some days, so the prefix is matched.
         */
        val SOURCE_REFUSALS = listOf(
            "Sign in to confirm you",
            "HTTP Error 429",
        )
    }
}
