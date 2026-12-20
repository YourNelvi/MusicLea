package com.musiclea.app.data.lyrics

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.musiclea.app.domain.lyrics.EmbedOutcome
import com.musiclea.app.domain.lyrics.LyricsEmbedder
import com.yausername.ffmpeg.FFmpeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Embeds lyrics metadata (`lyrics` tag — `©lyr` in M4A, `LYRICS` in Opus) into audio files
 * without re-encoding, using the FFmpeg binary bundled by `youtubedl-android-ffmpeg`.
 */
class FfmpegLyricsEmbedder(
    context: Context,
) : LyricsEmbedder {

    private val appContext = context.applicationContext

    override suspend fun embedInFile(file: File, lyrics: String): Boolean = withContext(Dispatchers.IO) {
        if (!file.isFile || lyrics.isBlank()) return@withContext false
        val ffmpegBinary = ensureFfmpegBinary() ?: return@withContext false
        val ext = file.extension.ifBlank { "m4a" }
        val tempOutput = File(
            file.parentFile ?: appContext.cacheDir,
            "${file.nameWithoutExtension}.lyrics.$ext",
        )
        try {
            val exitCode = runFfmpeg(ffmpegBinary, file, tempOutput, lyrics)
            if (exitCode != 0 || !tempOutput.isFile || tempOutput.length() <= 0L) {
                return@withContext false
            }
            if (!tempOutput.renameTo(file)) {
                tempOutput.copyTo(file, overwrite = true)
                tempOutput.delete()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            tempOutput.delete()
        }
    }

    override suspend fun embedInContentUri(
        contentUri: String,
        fileExtensionHint: String,
        lyrics: String,
    ): Boolean = embedInContentUriWithOutcome(contentUri, fileExtensionHint, lyrics) == EmbedOutcome.Success

    override suspend fun embedInContentUriWithOutcome(
        contentUri: String,
        fileExtensionHint: String,
        lyrics: String,
    ): EmbedOutcome = withContext(Dispatchers.IO) {
        if (lyrics.isBlank()) return@withContext EmbedOutcome.Failed("La letra está vacía.")
        val uri = runCatching { Uri.parse(contentUri) }.getOrNull()
            ?: return@withContext EmbedOutcome.Failed("Dirección de archivo no válida.")
        val resolver = appContext.contentResolver
        val displayExt = queryExtension(resolver, uri)
        val ext = resolveExtension(resolver.getType(uri), displayExt ?: fileExtensionHint)
        val tempInput = File(appContext.cacheDir, "lyrics_in_${System.nanoTime()}.$ext")
        try {
            val copied = resolver.openInputStream(uri)?.use { input ->
                tempInput.outputStream().use { output -> input.copyTo(output) }
                true
            } ?: false
            if (!copied) return@withContext EmbedOutcome.Failed("No se pudo leer el archivo original.")
            if (ensureFfmpegBinary() == null) {
                return@withContext EmbedOutcome.Failed("FFmpeg no está disponible en el dispositivo.")
            }
            if (!embedInFile(tempInput, lyrics)) {
                return@withContext EmbedOutcome.Failed("FFmpeg no pudo incrustar la letra en formato .$ext.")
            }

            val written = resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                java.io.FileOutputStream(pfd.fileDescriptor).use { output ->
                    output.channel.truncate(0)
                    tempInput.inputStream().use { input -> input.copyTo(output) }
                }
                true
            } ?: resolver.openOutputStream(uri, "w")?.use { output ->
                tempInput.inputStream().use { input -> input.copyTo(output) }
                true
            } ?: false
            if (written) {
                EmbedOutcome.Success
            } else {
                EmbedOutcome.Failed("Android no permitió sobrescribir el archivo.")
            }
        } catch (_: SecurityException) {
            EmbedOutcome.NeedsWritePermission
        } catch (error: Exception) {
            EmbedOutcome.Failed(error.message ?: "Error al escribir el archivo.")
        } finally {
            tempInput.delete()
        }
    }

    override suspend fun saveLrcFile(title: String, artist: String?, lyrics: String): Boolean =
        withContext(Dispatchers.IO) {
            if (lyrics.isBlank()) return@withContext false
            val baseName = listOfNotNull(
                title.trim().takeIf { it.isNotEmpty() },
                artist?.trim()?.takeIf { it.isNotEmpty() },
            ).joinToString(" - ")
                .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                .ifBlank { "letra" }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "$baseName.lrc")
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/SoundReel/Lyrics")
            }
            val resolver = appContext.contentResolver
            val uri = runCatching {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return@withContext false
            runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(lyrics.toByteArray(Charsets.UTF_8))
                } != null
            }.getOrDefault(false)
        }

    private fun ensureFfmpegBinary(): File? {
        runCatching { com.yausername.youtubedl_android.YoutubeDL.getInstance().init(appContext) }
        runCatching { FFmpeg.getInstance().init(appContext) }
        val nativeDir = appContext.applicationInfo.nativeLibraryDir
        val candidates = listOf(
            File(nativeDir, "libffmpeg.so"),
            File(appContext.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg"),
        )
        return candidates.firstOrNull { it.isFile && it.canExecute() }
            ?: candidates.firstOrNull { it.isFile }
    }

    private fun runFfmpeg(
        ffmpegBinary: File,
        input: File,
        output: File,
        lyrics: String,
    ): Int {
        val args = buildList {
            add(ffmpegBinary.absolutePath)
            add("-y")
            add("-i")
            add(input.absolutePath)
            add("-map")
            add("0")
            add("-c")
            add("copy")
            if (input.extension.equals("mp3", ignoreCase = true)) {
                add("-id3v2_version")
                add("3")
            }
            add("-metadata")
            add("lyrics=$lyrics")
            add(output.absolutePath)
        }
        val processBuilder = ProcessBuilder(args)
        val libPaths = listOfNotNull(
            appContext.applicationInfo.nativeLibraryDir,
            File(appContext.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
                .takeIf { it.isDirectory }
                ?.absolutePath,
            File(appContext.noBackupFilesDir, "youtubedl-android/packages/python/usr/lib")
                .takeIf { it.isDirectory }
                ?.absolutePath,
        ).joinToString(File.pathSeparator)
        if (libPaths.isNotEmpty()) {
            processBuilder.environment()["LD_LIBRARY_PATH"] = libPaths
        }
        processBuilder.redirectErrorStream(true)
        val process = processBuilder.start()
        process.inputStream.bufferedReader().use { it.readText() }
        return process.waitFor()
    }

    private fun queryExtension(resolver: android.content.ContentResolver, uri: Uri): String? =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getString(0) ?: return@use null
                name.substringAfterLast('.', "").lowercase().takeIf { it.isNotBlank() }
            }
        }.getOrNull()

    internal fun resolveExtension(mimeType: String?, hint: String): String = when {
        mimeType?.contains("opus", ignoreCase = true) == true ||
            mimeType?.contains("ogg", ignoreCase = true) == true -> "opus"
        mimeType?.contains("mpeg", ignoreCase = true) == true ||
            mimeType?.contains("mp3", ignoreCase = true) == true -> "mp3"
        mimeType?.contains("flac", ignoreCase = true) == true -> "flac"
        mimeType?.contains("wav", ignoreCase = true) == true -> "wav"
        mimeType?.contains("mp4", ignoreCase = true) == true ||
            mimeType?.contains("m4a", ignoreCase = true) == true -> "m4a"
        hint.isNotBlank() -> hint
        else -> "m4a"
    }
}
