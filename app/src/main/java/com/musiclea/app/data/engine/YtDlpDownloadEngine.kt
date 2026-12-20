package com.musiclea.app.data.engine

import android.content.Context
import com.musiclea.app.domain.engine.AudioStream
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.cookieStoreIdFor
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DownloadedFile
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.EngineAuthOptions
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.ResolvedSource
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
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
    private val cookies: CookieStore,
) : DownloadEngine {

    private val appContext = context.applicationContext

    private val initializationMutex = Mutex()

    /** Guards the one time check that decides whether the bundled engine needs to be replaced. */
    private val currencyMutex = Mutex()

    @Volatile
    private var initialized = false

    @Volatile
    private var currencyChecked = false

    override suspend fun resolve(url: String): ResolvedLink {
        ensureReady()
        return withContext(Dispatchers.IO) {
            // A playlist page and a song page are read differently: the wrapper's mapper only
            // describes one video, so the playlist is listed line by line instead.
            if (isPlaylistLink(url)) {
                ResolvedLink.Playlist(readPlaylist(url))
            } else {
                ResolvedLink.Track(readTrack(url))
            }
        }
    }

    override suspend fun listSubtitles(url: String): List<SubtitleTrack> {
        ensureReady()
        // A list has no subtitle set of its own: the entries are read one at a time and each one
        // is asked about when it becomes a download of its own.
        if (isPlaylistLink(url)) return emptyList()
        return withContext(Dispatchers.IO) {
            val auth = engineAuthFor(url, cookies)
            val request = YoutubeDLRequest(url)
                .applyArguments(listSubtitlesArguments(auth))
            val response = try {
                YoutubeDL.execute(request)
            } catch (error: Exception) {
                throw engineFailure(error, auth.hasSession)
            }
            buildSubtitleTracks(response.out)
        }
    }

    override suspend fun listEntries(url: String, maxEntries: Int?): ResolvedPlaylist {
        ensureReady()
        return withContext(Dispatchers.IO) { readPlaylist(url, maxEntries) }
    }

    private fun readTrack(url: String): ResolvedSource {
        val auth = engineAuthFor(url, cookies)
        val request = YoutubeDLRequest(url)
            .applyArguments(resolveArguments(auth))
        val info = try {
            YoutubeDL.getInfo(request)
        } catch (error: Exception) {
            throw engineFailure(error, auth.hasSession)
        }
        return buildResolvedSource(
            id = info.id,
            displayId = info.displayId,
            title = info.title,
            fullTitle = info.fulltitle,
            uploader = info.uploader,
            durationSeconds = info.duration,
            thumbnail = info.thumbnail,
            formats = info.formats.toRawFormats(),
            fallbackUrl = url,
            album = runCatching { info.javaClass.getMethod("getAlbum").invoke(info) as? String }.getOrNull(),
            trackNumber = runCatching {
                (info.javaClass.getMethod("getTrackNumber").invoke(info) as? Number)?.toInt()
                    ?: (info.javaClass.getMethod("getPlaylistIndex").invoke(info) as? Number)?.toInt()
            }.getOrNull(),
        )
    }

    private fun readPlaylist(url: String, maxEntries: Int? = null): ResolvedPlaylist {
        val auth = engineAuthFor(url, cookies)
        val request = YoutubeDLRequest(url)
            .applyArguments(playlistArguments(auth, maxEntries))
        val response = try {
            YoutubeDL.execute(request)
        } catch (error: Exception) {
            throw engineFailure(error, auth.hasSession)
        }
        return buildResolvedPlaylist(response.out)
    }

    override suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
    ): DownloadedFile = download(url, destination, options, processId, onProgress) {}

    override suspend fun download(
        url: String,
        destination: File,
        options: DownloadOptions,
        processId: String,
        onProgress: (Float) -> Unit,
        onTransferStats: (String?) -> Unit,
    ): DownloadedFile {
        ensureReady()
        if (!destination.exists() && !destination.mkdirs()) {
            throw DownloadEngineException("No se pudo crear la carpeta de descargas")
        }
        return withContext(Dispatchers.IO) {
            val auth = engineAuthFor(url, cookies)
            // The medium decides the whole request: audio is extracted into its own container,
            // video keeps the image and is merged with the sound only when it has to be.
            val arguments = when (options.outputType) {
                OutputType.AUDIO -> downloadArguments(audioPlan(options), options, destination, auth)
                OutputType.VIDEO -> videoDownloadArguments(videoPlan(options), options, destination, auth)
            }
            val request = YoutubeDLRequest(url)
                .applyArguments(arguments)
                .addCommands(artistMetadataCommands(options))
                .addCommands(titleCleanupCommands(options))
            val response = try {
                YoutubeDL.execute(request, processId) { percent, etaInSeconds, line ->
                    if (percent >= 0f) onProgress((percent / PERCENT).coerceIn(0f, 1f))
                    parseTransferStats(line, etaInSeconds)?.let(onTransferStats)
                }
            } catch (error: Exception) {
                deleteLeftovers(destination)
                throw engineFailure(error, auth.hasSession)
            }
            val file = selectProducedFile(destination.listFiles())
                ?: throw DownloadEngineException("La descarga terminó sin generar ningún archivo")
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
        return performUpdate()
    }

    /**
     * Gets the engine ready for real work.
     *
     * A bundled engine is already old the day the app ships: the sources it reads change faster
     * than the wrapper that carries it, and a download attempted with the factory copy fails with
     * a message the user cannot act on. The first real operation therefore updates the engine
     * once, off the main thread. When the update cannot be done, the bundled engine stays in
     * place, so an offline device still behaves like a device without a network instead of
     * failing before it tries.
     */
    private suspend fun ensureReady() {
        ensureInitialized()
        currencyMutex.withLock {
            if (currencyChecked) return
            currencyChecked = true
            // No version means the app has never replaced the copy it shipped with.
            if (version() != null) return
            performUpdate()
        }
    }

    /** Runs the update itself. The runtime must already be started. */
    private suspend fun performUpdate(): EngineUpdate = withContext(Dispatchers.IO) {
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
                    // ffmpeg no se enlaza estáticamente: sus bibliotecas viajan comprimidas en
                    // el propio APK y este paso las deja donde el proceso las busca.
                    FFmpeg.init(appContext)
                    YoutubeDL.init(appContext)
                } catch (error: Exception) {
                    throw DownloadEngineException("No se pudo iniciar el motor de descargas", error)
                }
            }
            initialized = true
        }
    }
}

/**
 * Hands a whole request to the engine, in the order it was written.
 *
 * The engine's builder has no way to express "an option with a value" and "a flag on its own"
 * at once, so a flag is written as a null value.
 */
private fun YoutubeDLRequest.applyArguments(
    arguments: List<Pair<String, String?>>,
): YoutubeDLRequest = apply {
    arguments.forEach { (name, value) ->
        if (value == null) addOption(name) else addOption(name, value)
    }
}

/**
 * The only cookie file a link may use: the jar of the service the link belongs to.
 *
 * A link without a known service, or a service without an imported jar, stays anonymous. It
 * never borrows another platform's cookies.
 */
internal fun cookieFileFor(url: String, cookies: CookieStore): File? =
    cookieStoreIdFor(url)?.let(cookies::file)

/**
 * The session one request may use.
 *
 * The request carries the jar of its own service and nothing else, so an OAuth token has no way
 * to reach the engine even if one is configured somewhere else in the app.
 */
internal fun engineAuthFor(url: String, cookies: CookieStore): EngineAuthOptions =
    EngineAuthOptions(cookieFileFor(url, cookies))

/**
 * The request that reads a source without producing a file.
 *
 * The preview is where a source that asks for a session answers differently, so the cookies are
 * read here too: without them the preview fails on exactly the links the download could handle.
 */
internal fun resolveArguments(auth: EngineAuthOptions): List<Pair<String, String?>> = buildList {
    addAll(commonArguments(auth))
}

/**
 * The prologue every request shares.
 *
 * The playlists the app never asks for and the optional session are the same on both requests,
 * so they live in one place instead of two lists kept in step by hand.
 */
internal fun commonArguments(auth: EngineAuthOptions): List<Pair<String, String?>> = buildList {
    add("--no-playlist" to null)
    // The bundled yt-dlp (2025.11.12) needs its embedded QuickJS runtime enabled explicitly so
    // extractors that face a JavaScript challenge (such as TikTok) can solve it.
    add(JS_RUNTIME_OPTION to JS_RUNTIME_VALUE)
    // The jar turns an age check or a bot check into a request the source already trusts.
    auth.cookieFile?.let { add("--cookies" to it.absolutePath) }
}

/**
 * The request that produces the audio file.
 *
 * This is the whole download configuration in one place: the same options a working command line
 * would pass, in the same order, so what the app asks the engine for can be read at a glance.
 */
internal fun downloadArguments(
    plan: AudioPlan,
    options: DownloadOptions,
    destination: File,
    auth: EngineAuthOptions,
): List<Pair<String, String?>> = buildList {
    addAll(commonArguments(auth))
    add("--format" to plan.formatSelector)
    // Every format is extracted, never trusted to the source: the selector's `best` fallback can
    // be a muxed video, and a video file must never reach the music collection. When the codec
    // already matches, the extractor remuxes instead of re-encoding, so the common path costs
    // nothing.
    add("--extract-audio" to null)
    add("--audio-format" to plan.container)
    add("--audio-quality" to plan.containerQuality)
    // The shared collection reads the artist from the file itself, so the tags travel inside the
    // file instead of being left to the scan that follows.
    add("--embed-metadata" to null)
    // The source writes its own catalog vocabulary into the file (genre=Music, a page
    // description, a purl). A player shows those as if the user had chosen them, so they are
    // dropped after the metadata postprocessor writes the tags. The playlist position rides in
    // the same call when the source reported one.
    metadataArguments(options)?.let { add("--ppa" to it) }
    if (plan.embedsCoverArt) {
        add("--embed-thumbnail" to null)
        // A source cover is usually a wide frame with the art in the middle; cropping it keeps
        // the collection grid from showing a letterboxed picture.
        add("--ppa" to THUMBNAIL_CROP)
    }
    // The source id is used as the file name because a title may hold characters that cannot live
    // in a file name. The readable name is added when the file is published to the shared music
    // collection.
    options.bandwidthLimit.ytDlpRate?.let { add("--limit-rate" to it) }
    add("--output" to "${destination.absolutePath}/%(id)s.%(ext)s")
    add("--newline" to null)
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
    formats: List<RawFormat>? = null,
    fallbackUrl: String,
    album: String? = null,
    trackNumber: Int? = null,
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
    audioStreams = buildAudioStreams(formats),
    videoQualities = buildVideoQualities(formats),
    album = album?.takeIf { it.isNotBlank() },
    trackNumber = trackNumber?.takeIf { it > 0 },
)

/**
 * One format as the engine reported it, cut down to the fields a picker needs.
 *
 * The engine's own format type is filled by the JSON mapper and cannot be built by hand, so the
 * choice is made over this shape and the mapper's answer is reduced to it before that.
 *
 * @property extension the container the stream is stored in, when the engine reported one.
 * @property height the vertical resolution, when the engine reported one.
 * @property width the horizontal resolution, when the engine reported one.
 * @property fileSizeBytes the size the engine estimated, when it knows one.
 */
internal data class RawFormat(
    val formatId: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val bitrateKbps: Int,
    val extension: String? = null,
    val height: Int? = null,
    val width: Int? = null,
    val fileSizeBytes: Long? = null,
)

/**
 * The audio the source can send, best first.
 *
 * Only streams that carry no video are kept: a muxed format would be downloaded whole and then
 * torn apart again by the extractor. Streams that report the same codec and bitrate are the same
 * choice to a user, so only the first of each survives.
 */
internal fun buildAudioStreams(formats: List<RawFormat>?): List<AudioStream> =
    formats.orEmpty()
        .filter { format ->
            format.videoCodec.equals(NO_VIDEO, ignoreCase = true) &&
                !format.audioCodec.isNullOrBlank() &&
                !format.audioCodec.equals(NO_VIDEO, ignoreCase = true)
        }
        .mapNotNull { format ->
            val id = format.formatId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            AudioStream(
                formatId = id,
                codec = codecName(format.audioCodec.orEmpty()),
                bitrateKbps = format.bitrateKbps.takeIf { it > 0 },
            )
        }
        .distinctBy { it.codec to it.bitrateKbps }
        .sortedByDescending { it.bitrateKbps ?: 0 }

/** Reduces the mapper's format list to the shape the choice is made over. */
internal fun List<VideoFormat>?.toRawFormats(): List<RawFormat> = orEmpty().map { format ->
    RawFormat(
        formatId = format.formatId,
        videoCodec = format.vcodec,
        audioCodec = format.acodec,
        bitrateKbps = format.abr,
        extension = format.ext,
        height = format.height,
        width = format.width,
        // The mapper reports the size twice: once as the exact number and once as an estimate.
        // The estimate is better than nothing when the exact size is missing.
        fileSizeBytes = format.fileSize ?: format.fileSizeApproximate,
    )
}

/**
 * The video qualities the source offers, best first.
 *
 * Only streams that carry an image are kept: an audio-only stream is not a video quality, and
 * offering it as one would promise a file the download cannot produce. The resolution comes from
 * the engine's own report, so a quality the source never offered is never shown.
 */
internal fun buildVideoQualities(formats: List<RawFormat>?): List<VideoQuality> =
    formats.orEmpty()
        .mapNotNull { format ->
            val id = format.formatId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val hasVideo = !format.videoCodec.isNullOrBlank() &&
                !format.videoCodec.equals(NO_VIDEO, ignoreCase = true)
            if (!hasVideo) return@mapNotNull null
            val hasAudio = !format.audioCodec.isNullOrBlank() &&
                !format.audioCodec.equals(NO_VIDEO, ignoreCase = true)
            VideoQuality(
                formatId = id,
                height = format.height?.takeIf { it > 0 },
                container = format.extension?.takeIf { it.isNotBlank() },
                hasVideo = hasVideo,
                hasAudio = hasAudio,
                sizeBytes = format.fileSizeBytes?.takeIf { it > 0 },
            )
        }
        .distinctBy { it.formatId }
        .sortedWith(
            compareByDescending<VideoQuality> { it.height ?: Int.MIN_VALUE }
                .thenByDescending { it.isCombined },
        )

/** The codec as a person names it, not as the source's MIME-ish string spells it. */
private fun codecName(acodec: String): String = when {
    acodec.startsWith("opus", ignoreCase = true) -> "opus"
    acodec.startsWith("mp4a", ignoreCase = true) -> "aac"
    acodec.startsWith("vorbis", ignoreCase = true) -> "vorbis"
    acodec.startsWith("mp3", ignoreCase = true) -> "mp3"
    else -> acodec.substringBefore('.').lowercase()
}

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
    return cleaned.ifEmpty { "La descarga falló" }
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

internal const val JS_RUNTIME_OPTION = "--js-runtime"
internal const val JS_RUNTIME_VALUE = "quickjs"

private const val PERCENT = 100f
private val SPEED_REGEX = Regex("""at\s+([0-9.]+\s*[KMG]i?B/s)""", RegexOption.IGNORE_CASE)

internal fun parseTransferStats(line: String?, etaInSeconds: Long): String? {
    val speed = line?.let { SPEED_REGEX.find(it)?.groupValues?.getOrNull(1)?.replace(" ", "") }
    val eta = etaInSeconds.takeIf { it > 0L }?.let { secs ->
        val mins = secs / 60L
        val rem = secs % 60L
        "%d:%02d".format(mins, rem)
    }
    return listOfNotNull(speed, eta?.let { "ETA $it" }).joinToString(" · ").takeIf { it.isNotEmpty() }
}

private const val NO_VIDEO = "none"
private const val MILLIS_PER_SECOND = 1000L
private const val PART_SUFFIX = ".part"
private const val YTDL_TEMP_MARKER = ".ytdl"
private const val ERROR_PREFIX = "ERROR:"

/**
 * Crops the cover to a square before it is embedded.
 *
 * The same postprocessor arguments the user's own command line passes, for the same reason: the
 * collection grid draws a square, and a wide cover is letterboxed inside it.
 *
 * The square is the smaller side of the cover, not the taller one. A cover that is taller than it
 * is wide (a vertical video, a TikTok) used to ask FFmpeg for a square bigger than the image
 * itself, and FFmpeg answered with an error that killed the download after the file was already
 * there. FFmpeg takes the square out of the middle of the cover, so the part that carries the art
 * is the part that survives.
 *
 * The comma inside the expression is escaped twice: the engine's argument parser takes one layer
 * of escaping off before FFmpeg ever sees the filter.
 */
private const val THUMBNAIL_CROP =
    "ThumbnailsConvertor+ffmpeg_o:-vf crop=min(iw\\\\,ih):min(iw\\\\,ih)"

/**
 * The arguments the download hands the metadata postprocessor, or null when it has nothing to
 * change.
 *
 * The junk tags and the playlist position travel together, because they are written by the same
 * ffmpeg invocation: asking for two `--ppa` values for the same processor would replace one with
 * the other.
 */
internal fun metadataArguments(options: DownloadOptions): String? = buildList {
    if (options.cleanJunkTags) addAll(JUNK_TAG_ARGUMENTS)
    // The playlist position is a fact about this download, so it is stamped here instead of being
    // guessed from a file name that only carries the number.
    options.trackNumber?.takeIf { it > 0 }?.let { add("-metadata track=$it") }
}.takeIf { it.isNotEmpty() }?.let(::metadataPostprocessor)

private fun metadataPostprocessor(arguments: List<String>): String =
    METADATA_PROCESSOR + arguments.joinToString(" ")

/**
 * Clears the tags YouTube writes about its own page instead of about the song.
 *
 * The metadata postprocessor has already written them by this point, so the arguments reach the
 * ffmpeg command that carries the tags over; an empty value removes the tag instead of setting
 * it to nothing.
 */
internal val JUNK_TAG_ARGUMENTS: List<String> =
    listOf("-metadata genre=", "-metadata synopsis=", "-metadata purl=", "-metadata comment=")
private const val METADATA_PROCESSOR = "Metadata+ffmpeg_o:"
