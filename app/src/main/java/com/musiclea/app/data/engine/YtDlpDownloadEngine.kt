package com.musiclea.app.data.engine

import android.content.Context
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.ResolvedSource
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The download engine backed by yt-dlp running inside the app.
 *
 * yt-dlp is a process, not a library call: it writes to standard output and reports progress by
 * printing lines. Everything it prints is treated as noise except the two facts the app needs,
 * which are read from the media metadata and from the files left in the destination directory.
 */
class YtDlpDownloadEngine(
    context: Context,
) : DownloadEngine {

    private val appContext = context.applicationContext

    private val initializationMutex = Mutex()

    @Volatile
    private var initialized = false

    override suspend fun resolve(url: String): ResolvedSource {
        ensureInitialized()
        return withContext(Dispatchers.IO) {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
            }
            val info = try {
                YoutubeDL.getInfo(request)
            } catch (error: Exception) {
                throw DownloadEngineException(describe(error), error)
            }
            buildResolvedSource(
                id = info.id,
                displayId = info.displayId,
                title = info.title,
                fullTitle = info.fulltitle,
                uploader = info.uploader,
                durationSeconds = info.duration,
                thumbnail = info.thumbnail,
                fallbackUrl = url,
            )
        }
    }

    override suspend fun download(
        url: String,
        destination: File,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile {
        ensureInitialized()
        if (!destination.exists() && !destination.mkdirs()) {
            throw DownloadEngineException("The download folder could not be created")
        }
        return withContext(Dispatchers.IO) {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--format", AUDIO_FORMAT)
                // The source id is used as the file name because a title may hold characters that
                // cannot live in a file name. The readable name is added when the file is
                // published to the shared music collection.
                addOption("--output", "${destination.absolutePath}/%(id)s.%(ext)s")
                addOption("--newline")
            }
            val response = try {
                YoutubeDL.execute(request, processId) { percent, _, _ ->
                    if (percent >= 0f) onProgress((percent / PERCENT).coerceIn(0f, 1f))
                }
            } catch (error: Exception) {
                deleteLeftovers(destination)
                throw DownloadEngineException(describe(error), error)
            }
            val file = selectProducedFile(destination.listFiles())
                ?: throw DownloadEngineException("The download finished without producing a file")
            DownloadedFile(
                file = file,
                extension = file.extension,
                bytes = file.length(),
            )
        }
    }

    override fun cancel(processId: String): Boolean = YoutubeDL.destroyProcessById(processId)

    override fun version(): String? = YoutubeDL.version(appContext)

    override suspend fun update(): EngineUpdate {
        // The runtime refuses to update before it starts, so the update pays for the start.
        ensureInitialized()
        return withContext(Dispatchers.IO) {
            try {
                when (YoutubeDL.updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.STABLE)) {
                    YoutubeDL.UpdateStatus.DONE -> EngineUpdate.Updated
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> EngineUpdate.AlreadyCurrent
                    null -> EngineUpdate.Failed("The engine did not report the result of the update")
                }
            } catch (error: Exception) {
                EngineUpdate.Failed(describeUpdateFailure(error))
            }
        }
    }

    /**
     * Starts the bundled runtime, at most once per process.
     *
     * The runtime unpacks its Python environment on the first call, which takes long enough to
     * be worth keeping off the main thread.
     */
    private suspend fun ensureInitialized() {
        if (initialized) return
        initializationMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                try {
                    YoutubeDL.init(appContext)
                } catch (error: Exception) {
                    throw DownloadEngineException("The download engine could not start", error)
                }
            }
            initialized = true
        }
    }
}

/**
 * Maps what the engine reported into what the app shows.
 *
 * Every field the source leaves empty falls back to something the interface can render, because
 * a download must never end with a blank title.
 */
internal fun buildResolvedSource(
    id: String?,
    displayId: String?,
    title: String?,
    fullTitle: String?,
    uploader: String?,
    durationSeconds: Int,
    thumbnail: String?,
    fallbackUrl: String,
): ResolvedSource = ResolvedSource(
    sourceId = id?.takeIf { it.isNotBlank() }
        ?: displayId?.takeIf { it.isNotBlank() }
        ?: fallbackUrl,
    title = title?.takeIf { it.isNotBlank() }
        ?: fullTitle?.takeIf { it.isNotBlank() }
        ?: fallbackUrl,
    artist = uploader?.takeIf { it.isNotBlank() },
    durationMs = durationSeconds.takeIf { it > 0 }?.toLong()?.times(MILLIS_PER_SECOND),
    thumbnailUrl = thumbnail?.takeIf { it.isNotBlank() },
)

/**
 * Picks the audio file the download left behind.
 *
 * yt-dlp keeps partial downloads under temporary names until they are complete, so those are
 * ignored. Anything else in the directory belongs to this attempt alone.
 */
internal fun selectProducedFile(files: Array<File>?): File? =
    files
        ?.filter { it.isFile }
        ?.filterNot { it.name.endsWith(PART_SUFFIX) || it.name.contains(YTDL_TEMP_MARKER) }
        ?.maxByOrNull { it.length() }

private fun deleteLeftovers(destination: File) {
    destination.listFiles()?.forEach { it.delete() }
}

/**
 * Turns an engine failure into one sentence.
 *
 * The engine reports the whole standard error stream, which carries the useful reason on its
 * last meaningful line.
 */
internal fun describe(error: Throwable): String {
    val lines = error.message.orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
    val text = lines.firstOrNull { it.startsWith(ERROR_PREFIX) }
        ?: lines.lastOrNull()
        ?: ""
    val cleaned = text.removePrefix(ERROR_PREFIX).trim()
    return cleaned.ifEmpty { "The download failed" }
}

/**
 * Explains why an engine update did not work.
 *
 * The runtime wraps the real failure in a generic message, so the cause is read too: the usual
 * cause is the rate limit of the unauthenticated release API.
 */
internal fun describeUpdateFailure(error: Throwable): String {
    val cause = error.cause?.message?.takeIf { it.isNotBlank() }
    val text = cause ?: error.message.orEmpty()
    val cleaned = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    return cleaned.ifEmpty { "The download engine could not be updated" }
}

private const val AUDIO_FORMAT = "bestaudio[ext=m4a]/bestaudio[ext=mp3]/bestaudio"
private const val PERCENT = 100f
private const val MILLIS_PER_SECOND = 1000L
private const val PART_SUFFIX = ".part"
private const val YTDL_TEMP_MARKER = ".ytdl"
private const val ERROR_PREFIX = "ERROR:"
