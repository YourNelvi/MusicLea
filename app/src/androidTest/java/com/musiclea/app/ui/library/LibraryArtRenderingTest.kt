package com.musiclea.app.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import com.musiclea.app.domain.model.Track
import com.musiclea.app.testing.seedCoroutinesTestExceptionCollector
import com.musiclea.app.ui.theme.MusicLeaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.util.Collections

/**
 * Draws the library rows and watches what the art slot asks for.
 *
 * The pure address builder and the mapper are tested on their own; this is the only place that
 * proves the row is wired to them, and that a cover the device cannot hand over leaves the music
 * mark in sight instead of an empty square.
 */
@RunWith(AndroidJUnit4::class)
class LibraryArtRenderingTest {

    companion object {
        /** The rule starts `runTest` in its own `apply`, before any `@Before`. */
        @JvmStatic
        @BeforeClass
        fun letRunTestStartOnThisDevice() {
            seedCoroutinesTestExceptionCollector()
        }

        /** Every picture the composition asked for, in the order it asked. */
        private val requested: MutableList<String> = Collections.synchronizedList(mutableListOf())

        private const val ALBUM_ART_42 = "content://media/external/audio/albumart/42"
    }

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun failEveryPictureRequest() {
        requested.clear()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val loader = ImageLoader.Builder(context)
            .components { add(RecordingFailureInterceptor(requested)) }
            .build()
        SingletonImageLoader.setUnsafe(loader)
    }

    @Test
    fun aTrackWithAnAlbumAsksForTheCoverOfThatAlbum() {
        show(track(albumId = 42L))

        awaitRequest()

        assertEquals(listOf(ALBUM_ART_42), requested.toList())
    }

    @Test
    fun aCoverThatCannotBeReadLeavesTheMusicMarkInSight() {
        show(track(albumId = 42L))

        awaitRequest()

        compose.onNodeWithText("♪").assertIsDisplayed()
    }

    @Test
    fun aTrackWithoutAnAlbumAsksForNoPicture() {
        show(track(albumId = null))

        compose.waitForIdle()

        assertTrue("a track without an album asked for $requested", requested.isEmpty())
        compose.onNodeWithText("♪").assertIsDisplayed()
    }

    private fun show(track: Track) {
        compose.setContent {
            MusicLeaTheme {
                TrackList(tracks = listOf(track))
            }
        }
    }

    private fun awaitRequest() {
        compose.waitUntil(timeoutMillis = 5_000L) { requested.isNotEmpty() }
    }

    private fun track(albumId: Long?) = Track(
        id = 17L,
        title = "Me at the zoo",
        artist = "jawed",
        album = null,
        durationMs = 19_000L,
        uri = "content://media/external/audio/media/17",
        albumId = albumId,
    )
}

/** Writes down every address the pipeline is asked for and refuses to produce a picture. */
private class RecordingFailureInterceptor(
    private val requested: MutableList<String>,
) : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        requested += chain.request.data.toString()
        throw IOException("this album stores no picture")
    }
}
