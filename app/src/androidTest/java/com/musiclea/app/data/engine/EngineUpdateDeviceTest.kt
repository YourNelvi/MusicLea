package com.musiclea.app.data.engine

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Updates the download engine on the device and proves the update path really works.
 *
 * The app ships an engine that is already old when the release is published, and a source that
 * asks for a browser impersonation (TikTok, for one) can only be read by a current engine. The
 * app offers the update in Settings, so this check exercises that same path on a real device:
 * the runtime starts, the stable release is fetched, and the version the app reports afterwards
 * is the one that is now on the phone.
 *
 * The check needs the network and it changes the engine the app uses, so it belongs to the device
 * suite and not to the unit suite.
 */
@RunWith(AndroidJUnit4::class)
class EngineUpdateDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun updatesTheEngineToTheCurrentStableRelease() = runBlocking {
        withContext(Dispatchers.IO) {
            FFmpeg.init(context)
            YoutubeDL.init(context)
        }

        val before = YoutubeDL.version(context)
        val status = withContext(Dispatchers.IO) {
            YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        }
        val after = YoutubeDL.version(context)

        val report = "engine before=$before after=$after status=$status"
        Log.i(TAG, report)
        // The device filters the log, so the report also lands in a file the host can read.
        val reportFile = requireNotNull(context.getExternalFilesDir(null))
            .resolve("engine-update.txt")
        reportFile.writeText(report)
        println(report)

        assertNotNull("the update reported no status", status)
        assertNotNull("the engine reports no version after the update", after)
        assertTrue(
            "the engine did not reach a current release: $report",
            status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE || after.orEmpty() > before.orEmpty(),
        )
    }

    private companion object {
        const val TAG = "MusicLeaEngine"
    }
}
