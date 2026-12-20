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
            val exitCode = if (ext.equals("opus", ignoreCase = true) || ext.equals("ogg", ignoreCase = true)) {
                runFfmpegOpus(ffmpegBinary, file, tempOutput, lyrics)
            } else {
                runFfmpeg(ffmpegBinary, file, tempOutput, lyrics)
            }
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
        configureFfmpegEnv(processBuilder)
        processBuilder.redirectErrorStream(true)
        val process = processBuilder.start()
        process.inputStream.bufferedReader().use { it.readText() }
        return process.waitFor()
    }

    /**
     * Ogg/Opus rejects `-map 0` when cover art is exposed as a video stream (`attached pic`).
     * Extracts the cover image, encodes it as a FLAC picture block inside `ffmetadata` alongside
     * `LYRICS`, and remuxes only the audio stream (`-map 0:a`) without re-encoding.
     */
    private fun runFfmpegOpus(
        ffmpegBinary: File,
        input: File,
        output: File,
        lyrics: String,
    ): Int {
        val workDir = input.parentFile ?: appContext.cacheDir
        val coverFile = File(workDir, "${input.nameWithoutExtension}.cover.img")
        val metaFile = File(workDir, "${input.nameWithoutExtension}.ffmeta.txt")
        try {
            execFfmpeg(
                ffmpegBinary,
                listOf("-y", "-i", input.absolutePath, "-an", "-c:v", "copy", "-f", "image2", coverFile.absolutePath),
            )
            execFfmpeg(
                ffmpegBinary,
                listOf("-y", "-i", input.absolutePath, "-f", "ffmetadata", metaFile.absolutePath),
            )
            val existingMeta = if (metaFile.isFile) metaFile.readText() else ";FFMETADATA1\n"
            val cleanedMeta = stripFfmetadataTag(existingMeta, "LYRICS")
            val pictureB64 = coverFile.takeIf { it.isFile && it.length() > 0L }
                ?.readBytes()
                ?.let(::buildFlacPictureBlockBase64)
            metaFile.writeText(
                buildString {
                    append(cleanedMeta)
                    if (!endsWith('\n')) append('\n')
                    if (pictureB64 != null) {
                        append("METADATA_BLOCK_PICTURE=")
                        append(pictureB64)
                        append('\n')
                    }
                    append("LYRICS=")
                    append(escapeFfmetadataValue(lyrics))
                    append('\n')
                },
            )
            return execFfmpeg(
                ffmpegBinary,
                listOf(
                    "-y",
                    "-i", input.absolutePath,
                    "-i", metaFile.absolutePath,
                    "-map", "0:a",
                    "-map_metadata", "1",
                    "-map_metadata:s:a:0", "1",
                    "-c", "copy",
                    output.absolutePath,
                ),
            )
        } finally {
            coverFile.delete()
            metaFile.delete()
        }
    }

    private fun execFfmpeg(ffmpegBinary: File, args: List<String>): Int {
        val pb = ProcessBuilder(listOf(ffmpegBinary.absolutePath) + args)
        configureFfmpegEnv(pb)
        pb.redirectErrorStream(true)
        val process = pb.start()
        process.inputStream.bufferedReader().use { it.readText() }
        return process.waitFor()
    }

    private fun configureFfmpegEnv(processBuilder: ProcessBuilder) {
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
    }

    private fun buildFlacPictureBlockBase64(imageBytes: ByteArray): String {
        val isPng = imageBytes.size >= 4 &&
            imageBytes[0] == 0x89.toByte() &&
            imageBytes[1] == 0x50.toByte() &&
            imageBytes[2] == 0x4E.toByte() &&
            imageBytes[3] == 0x47.toByte()
        val mime = (if (isPng) "image/png" else "image/jpeg").toByteArray(Charsets.US_ASCII)
        val buffer = java.nio.ByteBuffer.allocate(8 + mime.size + 24 + imageBytes.size)
            .order(java.nio.ByteOrder.BIG_ENDIAN)
        buffer.putInt(3) // Cover (front)
        buffer.putInt(mime.size)
        buffer.put(mime)
        buffer.putInt(0) // description length
        buffer.putInt(0) // width
        buffer.putInt(0) // height
        buffer.putInt(0) // color depth
        buffer.putInt(0) // indexed colors
        buffer.putInt(imageBytes.size)
        buffer.put(imageBytes)
        return android.util.Base64.encodeToString(buffer.array(), android.util.Base64.NO_WRAP)
    }

    private fun escapeFfmetadataValue(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\', '=', ';', '#' -> {
                    append('\\')
                    append(ch)
                }
                '\n' -> append("\\\n")
                '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    private fun stripFfmetadataTag(metadata: String, key: String): String {
        val lines = metadata.lines()
        val out = mutableListOf<String>()
        var skipping = false
        for (line in lines) {
            if (skipping) {
                skipping = line.endsWith("\\")
                continue
            }
            if (line.startsWith("$key=", ignoreCase = true)) {
                skipping = line.endsWith("\\")
                continue
            }
            out.add(line)
        }
        return out.joinToString("\n")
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
