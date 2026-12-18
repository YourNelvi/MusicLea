package com.musiclea.app.data.engine

import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.data.publish.MediaStorePublisher
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.defaultVideoQuality
import com.musiclea.app.domain.publish.PublishMetadata
import com.musiclea.app.domain.publish.VIDEO_COLLECTION_ROOT
import com.musiclea.app.domain.publish.deliveryName
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Downloads real videos from real sources, on a real device.
 *
 * The audio path has its own check; this one proves the video path end to end: the engine reads
 * the link, picks a quality under the ceiling, writes a file that really carries a picture, and
 * the file lands in the movies collection where the video library reads it from.
 *
 * The run asks the source anonymously, with a scratch cookie store that is not the app's own, so
 * it proves the public path: a source that answers with a demand for a signed-in session skips
 * the run with the reason instead of turning red, because no engine change can answer it and
 * authentication is optional in MusicLea. Every other failure fails the run.
 */
@RunWith(AndroidJUnit4::class)
class RealVideoDownloadDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * A store rooted in a scratch directory, so these runs ask the source anonymously.
     *
     * It must not point at the app's own `filesDir/cookies`: on a device where a jar was imported
     * for that service, that would silently run the download with credentials while this comment
     * claims the anonymous path.
     */
    private fun cookieStore(): FileCookieStore =
        FileCookieStore(File(context.cacheDir, "device-test-video-cookies"))

    @Test
    fun downloadsTheInstagramReelAndPublishesIt() = runBlocking {
        verifyVideo(INSTAGRAM_REEL, "instagram")
    }

    @Test
    fun downloadsTheFacebookReelAndPublishesIt() = runBlocking {
        verifyVideo(FACEBOOK_REEL, "facebook")
    }

    @Test
    fun downloadsThePinterestVideoPinAndPublishesIt() = runBlocking {
        verifyVideo(PINTEREST_VIDEO_PIN, "pinterest")
    }

    /** Reads the link, downloads the video and checks it lands in the movies collection. */
    private suspend fun verifyVideo(url: String, name: String) {
        val engine = YtDlpDownloadEngine(context, cookieStore())
        val resolved = readSource(engine, url, name)
        assertTrue("the source reported no title ($name)", resolved.title.isNotBlank())

        // The same choice the home screen makes: the best quality the source reported under the
        // ceiling, or nothing pinned when the source reported no quality at all.
        val quality = defaultVideoQuality(resolved.videoQualities, ResolutionCap.P1080)
        Log.i(
            TAG,
            "$name: title=${resolved.title} qualities=${resolved.videoQualities.map { it.label }} " +
                "chosen=${quality?.label}",
        )

        val directory = File(context.cacheDir, "real-video-$name").apply { deleteRecursively() }
        val progress = mutableListOf<Float>()
        val downloaded = downloadVideo(engine, url, directory, quality, name, progress)

        assertTrue("the engine wrote no bytes ($name)", downloaded.bytes > 0)
        assertTrue("the file is missing ($name)", downloaded.file.isFile)
        assertTrue(
            "the delivered file is not a video container ($name): ${downloaded.extension}",
            downloaded.extension.lowercase() in VIDEO_CONTAINERS,
        )
        assertTrue("the engine reported no progress ($name)", progress.isNotEmpty())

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
                    album = null,
                    durationMs = resolved.durationMs,
                    fileName = expectedName,
                    folder = VIDEO_COLLECTION_ROOT,
                    outputType = OutputType.VIDEO,
                ),
            ),
        )

        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.RELATIVE_PATH,
                ),
                "${MediaStore.Video.Media.DISPLAY_NAME} = ?",
                arrayOf(expectedName),
                null,
            ).use { cursor ->
                assertTrue(
                    "the video collection does not list the download ($name)",
                    cursor!!.moveToFirst(),
                )
                assertEquals(expectedName, cursor.getString(0))
                assertEquals(downloaded.bytes, cursor.getLong(1))
                // MediaStore reports the relative path with a trailing slash.
                assertEquals("$VIDEO_COLLECTION_ROOT/", cursor.getString(2))
            }

            assertFalse("the private copy was left behind ($name)", downloaded.file.exists())
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    /** The single video the link names, or a failed run when it is not one. */
    private suspend fun readSource(
        engine: YtDlpDownloadEngine,
        url: String,
        name: String,
    ): ResolvedSource = try {
        val link = engine.resolve(url)
        (link as? ResolvedLink.Track)?.source
            ?: throw AssertionError("the link is not a single video ($name): $link")
    } catch (error: DownloadEngineException) {
        reportOrSkip(error, name)
    }

    /** The video file, or a failed run with the engine's own words about why there is none. */
    private suspend fun downloadVideo(
        engine: YtDlpDownloadEngine,
        url: String,
        directory: File,
        quality: com.musiclea.app.domain.engine.VideoQuality?,
        name: String,
        progress: MutableList<Float>,
    ): com.musiclea.app.domain.engine.DownloadedFile = try {
        engine.download(
            url = url,
            destination = directory,
            options = DownloadOptions(
                outputType = OutputType.VIDEO,
                resolutionCap = ResolutionCap.P1080,
                videoQuality = quality,
                // Subtitles travel only when a language is picked, and this run picks none.
                subtitleLanguage = null,
            ),
            processId = "real-video-test-$name",
        ) { progress.add(it) }
    } catch (error: DownloadEngineException) {
        reportOrSkip(error, name)
    }

    /**
     * Turns an engine failure into the truth about the source.
     *
     * A demand for a signed-in session is the source refusing an anonymous request, so the run
     * skips with the reason: authentication is optional in MusicLea and no engine change answers
     * it. Every other failure fails the run with the engine's own line, because that is the only
     * way to see what is really broken.
     */
    private fun reportOrSkip(error: DownloadEngineException, name: String): Nothing {
        val detail = error.detail
            ?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(300)
            ?: error.message.orEmpty()
        if (error.code?.needsSession == true) {
            assumeTrue(
                "the source asked for a signed-in session ($name): $detail",
                false,
            )
        }
        throw AssertionError(
            "the engine could not deliver the video ($name): " +
                "${error.code?.message ?: "unknown failure"} - $detail",
        )
    }

    private companion object {
        const val TAG = "MusicLeaVideo"

        /** The reel the user asked to be tried. */
        const val INSTAGRAM_REEL = "https://www.instagram.com/reel/Df76ZRDq6W7/?avpt=NTc4MTIwNjQ2YQ=="

        /** The reel the user asked to be tried. */
        const val FACEBOOK_REEL = "https://www.facebook.com/share/r/1A27RnvUdP/"

        /**
         * A Pinterest video pin.
         *
         * Pinterest serves its videos as one file with the picture and the sound together, so it
         * is the source that proves the video request asks for a whole file when there is no
         * separate video stream to pick.
         */
        const val PINTEREST_VIDEO_PIN = "https://www.pinterest.com/pin/664281013778109217/"

        /** The containers a video may arrive in. */
        val VIDEO_CONTAINERS = setOf("mp4", "webm", "mkv", "mov", "m4v", "avi", "flv", "ts")
    }
}
