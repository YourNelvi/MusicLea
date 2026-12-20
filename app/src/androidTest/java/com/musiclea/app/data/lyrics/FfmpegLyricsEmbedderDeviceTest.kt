package com.musiclea.app.data.lyrics

import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.musiclea.app.domain.lyrics.EmbedOutcome
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FfmpegLyricsEmbedderDeviceTest {

    @Test
    fun embedsLyricsIntoM4aAndMp3ContentUrisOnDevice() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)

        val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        assertTrue("Expected executable libffmpeg.so in nativeLibraryDir", ffmpeg.isFile)

        val libPath = listOfNotNull(
            context.applicationInfo.nativeLibraryDir,
            File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
                .takeIf { it.isDirectory }
                ?.absolutePath,
            File(context.noBackupFilesDir, "youtubedl-android/packages/python/usr/lib")
                .takeIf { it.isDirectory }
                ?.absolutePath,
        ).joinToString(File.pathSeparator)

        val tempM4a = File(context.cacheDir, "test_lyrics_${System.nanoTime()}.m4a")
        val genProc = ProcessBuilder(
            ffmpeg.absolutePath, "-y",
            "-f", "s16le", "-ar", "44100", "-ac", "1", "-t", "1",
            "-i", "/dev/zero",
            "-c:a", "aac",
            tempM4a.absolutePath,
        ).apply {
            environment()["LD_LIBRARY_PATH"] = libPath
            redirectErrorStream(true)
        }.start()
        val genOutput = genProc.inputStream.bufferedReader().readText()
        assertEquals("ffmpeg failed: $genOutput", 0, genProc.waitFor())
        assertTrue(tempM4a.isFile && tempM4a.length() > 0L)

        val embedder = FfmpegLyricsEmbedder(context)
        assertTrue("embedInFile should succeed", embedder.embedInFile(tempM4a, "[00:01.00] Linea de prueba"))

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "test_lyrics_${System.nanoTime()}.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/SoundReelTest")
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)!!
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                tempM4a.inputStream().use { it.copyTo(out) }
            }
            val outcome = embedder.embedInContentUriWithOutcome(
                contentUri = uri.toString(),
                fileExtensionHint = "m4a",
                lyrics = "[00:02.00] Letra incrustada",
            )
            assertEquals(EmbedOutcome.Success, outcome)
        } finally {
            context.contentResolver.delete(uri, null, null)
            tempM4a.delete()
        }

        val tempOpus = File(context.cacheDir, "test_lyrics_${System.nanoTime()}.opus")
        val opusProc = ProcessBuilder(
            ffmpeg.absolutePath, "-y",
            "-f", "s16le", "-ar", "48000", "-ac", "1", "-t", "1",
            "-i", "/dev/zero",
            "-c:a", "libopus",
            tempOpus.absolutePath,
        ).apply {
            environment()["LD_LIBRARY_PATH"] = libPath
            redirectErrorStream(true)
        }.start()
        val opusOut = opusProc.inputStream.bufferedReader().readText()
        assertEquals("opus gen failed: $opusOut", 0, opusProc.waitFor())
        assertTrue(
            "embedInFile should succeed for .opus",
            embedder.embedInFile(tempOpus, "[00:01.00] Linea 1\n[00:02.00] Linea 2"),
        )
        tempOpus.delete()
    }
}
