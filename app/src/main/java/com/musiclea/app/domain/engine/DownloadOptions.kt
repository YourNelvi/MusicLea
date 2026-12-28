package com.musiclea.app.domain.engine

import com.musiclea.app.domain.publish.COLLECTION_ROOT
import com.musiclea.app.domain.publish.VIDEO_COLLECTION_ROOT

/**
 * The container the finished file is delivered in.
 *
 * Both come straight from the source and cost nothing: the extractor repackages the audio when the
 * codec already matches, and never rebuilds it just to change the wrapper. Converting to a third
 * format would only add a loss the source never had.
 */
enum class AudioFormat {
    /** Native to the sources that stream it. No conversion, no re-encoding. */
    OPUS,

    /** Native to the sources that stream it. No conversion, no re-encoding. */
    M4A,
}

/**
 * How much of the source audio the file keeps.
 *
 * The source is the ceiling: a target above what the source sends is not a higher quality, only a
 * larger file, so the engine copies the source instead of encoding up to it.
 */
enum class AudioQuality {
    /** Whatever the source sends, copied when the codec matches. */
    AUTO,

    /** A ceiling of about 96 kbps. */
    Q96,

    /** A ceiling of about 128 kbps. */
    Q128,

    /** A ceiling of about 160 kbps. */
    Q160,

    /** The maximum the source can deliver. */
    Q192,
}

/** Format used when embedding song lyrics into an audio file. */
enum class LyricsMode {
    /** Timestamped LRC lyrics when available, falling back to plain text. */
    SYNCED,

    /** Plain text lyrics without timestamps. */
    PLAIN,
}

/** What happens when the song being downloaded is already in the collection. */
enum class DuplicatePolicy {
    /** Ask, then let the user replace or keep both. */
    ASK,

    /** Skip the download and keep the file that is already there. */
    SKIP,

    /** Download again and replace the existing file. */
    REPLACE,

    /** Download again and keep both files. */
    KEEP_BOTH,
}

/** Where a published file is placed under the music collection. */
enum class FolderLayout {
    /** `Music/MusicLea/`. */
    FLAT,

    /** `Music/MusicLea/<artist>/`. */
    ARTIST,

    /** `Music/MusicLea/<artist>/<album>/`. */
    ARTIST_ALBUM,

    /** `Music/MusicLea/<playlist>/`. */
    PLAYLIST,
}

/** How the published file is named. */
enum class NamePattern {
    /** `Title - Artist.ext`. */
    TITLE_ARTIST,

    /** `01 - Title.ext`, with the track number when the source has one. */
    INDEX_TITLE,

    /** `Title.ext`. */
    TITLE,
}

/**
 * How many downloads may run at the same time.
 *
 * Every download takes a process, a network connection and a decoder, so a handful of them at
 * once is already a lot for a phone. The rest wait their turn, still queued, instead of starting
 * and making the app crawl.
 */
enum class MaxConcurrentDownloads(val limit: Int) {
    TWO(2),
    THREE(3),
    FOUR(4),
    FIVE(5),
}

/** How the app reports finished downloads in the notification shade. */
enum class ResultNotifications {
    /** One notification that counts what finished: `12 completadas · 2 con error`. */
    SUMMARY,

    /** One notification per finished download. */
    EACH,

    /** No notification for results; only the progress while downloading. */
    NONE,
}

enum class BandwidthLimit(val ytDlpRate: String?) {
    UNLIMITED(null),
    MB_5("5M"),
    MB_2("2M"),
    MB_1("1M"),
    KB_500("500K"),
}

/** What the user asked a download to produce, and how it is delivered. */
data class DownloadOptions(
    val format: AudioFormat = AudioFormat.OPUS,
    val quality: AudioQuality = AudioQuality.AUTO,
    /**
     * The resolution ceiling a video download never goes over.
     *
     * It is a limit to save space, so it tops out at 1080p: the qualities on offer are the ones
     * the engine reported for that link, never one above this height.
     */
    val resolutionCap: ResolutionCap = ResolutionCap.P1080,
    /**
     * Whether the video section lists the subtitles a link has and can embed the one picked.
     *
     * Subtitles are never downloaded on their own: only the language the user asks for during a
     * video download is written, and only when this setting allows it.
     */
    val downloadSubtitles: Boolean = true,
    /** How many downloads may run at the same time. */
    val maxConcurrentDownloads: MaxConcurrentDownloads = MaxConcurrentDownloads.FOUR,
    /** Optional per-download speed limit passed to yt-dlp (`--limit-rate`). */
    val bandwidthLimit: BandwidthLimit = BandwidthLimit.UNLIMITED,
    /** Restricts downloads to unmetered / Wi-Fi connections. */
    val wifiOnly: Boolean = false,
    /** Only starts or retries downloads while the phone is charging. */
    val chargingOnly: Boolean = false,
    /** Picks up the downloads a closed app left half way when the app opens again. */
    val resumeInterrupted: Boolean = true,
    /** How finished downloads are announced. */
    val resultNotifications: ResultNotifications = ResultNotifications.SUMMARY,
    /** Ask which of the available audio streams to use right after the link resolves. */
    val askQualityOnPaste: Boolean = true,
    /** Embed the cover in the file. */
    val embedCover: Boolean = true,
    /** Crop the cover to a square before embedding it. */
    val cropCover: Boolean = true,
    /** Fetch lyrics from LRCLIB and embed them in downloaded audio files. */
    val embedLyrics: Boolean = false,
    /** Allow saving standalone `.lrc` files into Download/SoundReel/Lyrics. */
    val saveLrcFile: Boolean = false,
    /** Preferred lyrics format when [embedLyrics] is enabled or fetching manually. */
    val lyricsMode: LyricsMode = LyricsMode.SYNCED,
    /** Remove the tags the source adds for its own catalog (`genre`, `synopsis`, `purl`). */
    val cleanJunkTags: Boolean = true,
    /** Clean the title tag (`(Official Video)`, `- Topic`, `VEVO`). */
    val cleanTitle: Boolean = true,
    /** Apply the same title cleanup to the file name. */
    val cleanFileName: Boolean = false,
    val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.ASK,
    val folderLayout: FolderLayout = FolderLayout.FLAT,
    val namePattern: NamePattern = NamePattern.TITLE_ARTIST,
    val audioFolder: String = COLLECTION_ROOT,
    val videoFolder: String = VIDEO_COLLECTION_ROOT,
    /**
     * The source stream the user pinned in the preview, or null to let the engine pick the best.
     *
     * It describes one download, not a preference, so it is never stored: the repository copies it
     * onto the choices it reads when the attempt starts.
     */
    val sourceStreamId: String? = null,
    /**
     * Position of the song in the playlist it came from, or null for a single link.
     *
     * Like [sourceStreamId] it describes one attempt, never a preference, so it is not stored.
     */
    val trackNumber: Int? = null,
    /**
     * The playlist the attempt came from, used to name the folder when that layout is chosen.
     *
     * It describes one attempt, so it is not stored either.
     */
    val playlistTitle: String? = null,
    /**
     * Which kind of media this attempt produces.
     *
     * It describes one attempt, not a preference, so it is not stored: the home screen picks the
     * medium the user is looking at and the attempt carries it down.
     */
    val outputType: OutputType = OutputType.AUDIO,
    /**
     * The video quality the user chose in the preview, or null to let the engine pick the best
     * one under the ceiling.
     *
     * Like [sourceStreamId] it describes one attempt, so it is not stored.
     */
    val videoQuality: VideoQuality? = null,
    /**
     * The subtitle language the user picked in the preview, or null for no subtitles.
     *
     * Like [videoQuality] it describes one attempt, not a preference, so it is not stored.
     */
    val subtitleLanguage: String? = null,
    /**
     * Performing/main artist to stamp into the embedded artist tag instead of yt-dlp's
     * description-parsed artist list (which on YouTube Music can include songwriters' real names).
     *
     * Like [trackNumber] it describes one attempt, never a preference, so it is not stored.
     */
    val artistOverride: String? = null,
)
