package com.musiclea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.ResolvedLink
import com.musiclea.app.domain.engine.ResolvedPlaylist
import com.musiclea.app.domain.engine.SubtitleTrack
import com.musiclea.app.domain.engine.VideoQuality
import com.musiclea.app.domain.engine.cookieStoreIdFor
import com.musiclea.app.domain.engine.selectVideoQualities
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.repository.DuplicateDecision
import com.musiclea.app.domain.repository.DuplicateResolution
import com.musiclea.app.domain.repository.StartDownload
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val url: String = "",
    val current: Download? = null,
    val progress: Float = 0f,
    val rejection: String? = null,
    /** What the screen says when the link needs a session the user has not configured yet. */
    val sessionNotice: String? = null,
    /**
     * The service whose jar the link needs, when the link belongs to a known one.
     *
     * It is null for a link on a service the app does not know: there is no jar to offer there,
     * so the screen only says what the engine said.
     */
    val sessionService: CookieStoreId? = null,
    /** Whether [sessionService] already had a cookie jar that failed or was blocked. */
    val sessionNeedsReauth: Boolean = false,
    val options: DownloadOptions = DownloadOptions(),
    val preview: ResolvedLink? = null,
    val previewReading: Boolean = false,
    /** The source stream the user pinned for the next download, or null for the best one. */
    val chosenStreamId: String? = null,
    /** The duplicate the next download is waiting on, if any. */
    val duplicate: DuplicateDecision? = null,
    /** Which of the two questions about [duplicate] the screen is asking. */
    val duplicateStep: DuplicateStep = DuplicateStep.CONFIRM,
    /** Which kind of download the screen is set up for. */
    val mode: HomeMode = HomeMode.AUDIO,
    /** The video qualities this link really has, under the ceiling the user set. */
    val videoQualities: List<VideoQuality> = emptyList(),
    /** The quality the next video download asks for, or null when the link has none. */
    val selectedVideoQuality: VideoQuality? = null,
    /** The subtitle languages the source reported for this link, once asked for. */
    val subtitles: List<SubtitleTrack> = emptyList(),
    /** The subtitle language the next video download embeds, or null for none. */
    val selectedSubtitleLanguage: String? = null,
    /** Whether the source has already been asked which subtitles the link has. */
    val subtitlesListed: Boolean = false,
    /** Whether the listing the user asked for is still in flight. */
    val subtitlesLoading: Boolean = false,
    /** The playlist currently shown in the selection dialog, if any. */
    val playlistPicker: ResolvedPlaylist? = null,
    /** The entry IDs selected for download inside [playlistPicker]. */
    val selectedPlaylistEntryIds: Set<String> = emptySet(),
)

/** The two questions a duplicate asks: download again, then what to do with the old copy. */
enum class DuplicateStep {
    CONFIRM,
    CHOOSE,
}

class HomeViewModel(
    private val repository: DownloadRepository,
    private val settings: DownloadSettings,
    private val cookies: CookieStore,
) : ViewModel() {

    private val url = MutableStateFlow("")
    private val rejection = MutableStateFlow<String?>(null)
    private val sessionNotice = MutableStateFlow<String?>(null)
    private val sessionService = MutableStateFlow<CookieStoreId?>(null)
    private val preview = MutableStateFlow<ResolvedLink?>(null)
    private val previewReading = MutableStateFlow(false)
    private val chosenStreamId = MutableStateFlow<String?>(null)
    private val chosenVideoQualityId = MutableStateFlow<String?>(null)
    private val chosenSubtitleLanguage = MutableStateFlow<String?>(null)
    private val subtitles = MutableStateFlow<List<SubtitleTrack>>(emptyList())
    private val subtitlesListed = MutableStateFlow(false)
    private val subtitlesLoading = MutableStateFlow(false)
    private val duplicateStep = MutableStateFlow(DuplicateStep.CONFIRM)
    private val playlistPicker = MutableStateFlow<ResolvedPlaylist?>(null)
    private val selectedPlaylistEntryIds = MutableStateFlow<Set<String>>(emptySet())

    /** Which kind of download the screen is set up for. */
    private val mode = MutableStateFlow(HomeMode.AUDIO)

    /** The first question waiting for an answer, with the step the screen is on. */
    private val duplicatePrompt =
        combine(repository.observeDecisions(), duplicateStep) { waiting, step ->
            Pair(waiting.firstOrNull(), step)
        }

    /**
     * The two things the screen says about the link: why it was refused, and what the content
     * needs from the user.
     */
    private val notices =
        combine(rejection, sessionNotice, sessionService) { rejected, session, service ->
            Notices(rejected, session, service)
        }

    /** The read the current link asked for, cancelled when the link changes under it. */
    private var previewJob: Job? = null

    /** The subtitle listing the user asked for, cancelled when the link changes under it. */
    private var subtitlesJob: Job? = null

    /**
     * The generation of the link whose read owns the line and the card.
     *
     * A cancelled read answers when the engine's blocking call returns, which can be long after
     * the next read started. Without this, that late answer would clear a hint it no longer owns.
     */
    private var previewGeneration = 0

    /** The latest download belonging to the active section, with its live progress. */
    private val activeDownload = combine(
        repository.observeDownloads(),
        repository.observeProgress(),
        mode,
    ) { downloads, progress, currentMode ->
        val current = downloads.firstOrNull { it.outputType == currentMode.outputType }
        ActiveDownload(
            download = current,
            progress = current?.let { progress[it.id] } ?: 0f,
            mode = currentMode,
        )
    }

    private val screen = combine(
        url,
        notices,
        activeDownload,
        settings.options,
    ) { url, notices, active, options ->
        HomeUiState(
            url = url,
            current = active.download,
            progress = active.progress,
            rejection = notices.rejection,
            sessionNotice = notices.session,
            sessionService = notices.service,
            sessionNeedsReauth = notices.service?.let { cookies.status(it).exists } == true,
            options = options,
            mode = active.mode,
        )
    }

    /** What the link was read as, and what the user pinned on it. */
    private val previewState = combine(
        preview,
        previewReading,
        chosenStreamId,
        chosenVideoQualityId,
    ) { source, reading, streamId, qualityId ->
        PreviewState(source = source, reading = reading, streamId = streamId, qualityId = qualityId)
    }

    /** The playlist selection dialog state. */
private data class PlaylistDialogState(
    val playlist: ResolvedPlaylist?,
    val selectedIds: Set<String>,
)

/** The subtitles the link was asked about, and the language the user pinned. */
    private val subtitleState = combine(
        subtitles,
        subtitlesListed,
        subtitlesLoading,
        chosenSubtitleLanguage,
    ) { tracks, listed, loading, selected ->
        SubtitleState(tracks = tracks, listed = listed, loading = loading, selected = selected)
    }

    /** The playlist selection dialog state. */
    private val playlistDialogState = combine(
        playlistPicker,
        selectedPlaylistEntryIds,
    ) { playlist, selectedIds ->
        PlaylistDialogState(playlist = playlist, selectedIds = selectedIds)
    }

    val uiState: StateFlow<HomeUiState> =
        combine(screen, previewState, duplicatePrompt, subtitleState, playlistDialogState) {
                state, read, prompt, subtitle, playlistDialog ->
            // The qualities on offer are the ones this link really has, never more than the
            // ceiling allows. The best one is preselected, so the user can start without reading
            // the list and still change it.
            val offered = selectVideoQualities(
                reported = read.source.videoQualities(),
                cap = state.options.resolutionCap,
            )
            val selected = offered.firstOrNull { it.formatId == read.qualityId } ?: offered.firstOrNull()
            state.copy(
                preview = read.source,
                previewReading = read.reading,
                chosenStreamId = read.streamId,
                videoQualities = offered,
                selectedVideoQuality = selected,
                duplicate = prompt.first,
                duplicateStep = prompt.second,
                subtitles = subtitle.tracks,
                subtitlesListed = subtitle.listed,
                subtitlesLoading = subtitle.loading,
                selectedSubtitleLanguage = subtitle.selected,
                playlistPicker = playlistDialog.playlist,
                selectedPlaylistEntryIds = playlistDialog.selectedIds,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = HomeUiState(options = settings.current()),
        )

    fun onUrlChange(value: String) {
        url.value = value
        rejection.value = null
        // The notice belongs to the link it was read from: a new link starts with nothing said
        // about it until the read answers.
        sessionNotice.value = null
        // The service named by the notice belonged to the previous link too.
        sessionService.value = null
        // The card belongs to the link it was read from. Dropping it here means a title from the
        // previous link is never shown under a new one while the new read is still in flight.
        preview.value = null
        previewReading.value = false
        // The stream belonged to the previous link's format list.
        chosenStreamId.value = null
        // The quality belonged to the previous link's video list.
        chosenVideoQualityId.value = null
        // The subtitles listed for the old link, and the language picked from them, go too.
        chosenSubtitleLanguage.value = null
        subtitles.value = emptyList()
        subtitlesListed.value = false
        subtitlesLoading.value = false
        subtitlesJob?.cancel()
        playlistPicker.value = null
        selectedPlaylistEntryIds.value = emptySet()
        previewGeneration++
        previewJob?.cancel()

        if (value.isBlank()) return
        val generation = previewGeneration
        previewJob = viewModelScope.launch {
            // Reading on every keystroke would ask the source about text that is still half typed.
            delay(PREVIEW_DEBOUNCE_MILLIS)
            // The first read of a process starts the engine, which can take half a minute. The
            // line appears only once the wait is long enough to look like a stall; a read that
            // answers quickly never shows it.
            val hint = launch {
                delay(PREVIEW_HINT_MILLIS)
                previewReading.value = true
            }
            try {
                // A link the engine cannot read is not an error worth showing: the button under it
                // already refuses to start the download and says why. A link that needs a session
                // is the exception, because the user can answer it by importing a jar for that
                // service, and the app stays usable either way. Cancellation is not a failure,
                // though, so it must travel instead of being swallowed as a failed read.
                val resolved = try {
                    repository.preview(value)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    val notice = (error as? DownloadEngineException)
                        ?.takeIf { it.code?.needsSession == true }
                        ?.message
                    if (generation == previewGeneration) {
                        sessionNotice.value = notice
                        // The jar that can answer this link is the one of the service the link
                        // belongs to. A link on a service the app does not know names none, so
                        // no jar of another platform is ever offered for it.
                        sessionService.value = if (notice != null) cookieStoreIdFor(value) else null
                    }
                    null
                }
                // An abandoned read answers late, after the link changed under it; its track
                // belongs to the old link and must not be shown under the new one.
                if (generation == previewGeneration) {
                    preview.value = resolved
                    if (resolved is ResolvedLink.Playlist && resolved.playlist.entries.isNotEmpty()) {
                        playlistPicker.value = resolved.playlist
                        selectedPlaylistEntryIds.value =
                            resolved.playlist.entries.map { it.sourceId }.toSet()
                    }
                    // A read that worked says nothing about sessions, so the notice it replaced
                    // goes away with it.
                    if (resolved != null) sessionNotice.value = null
                }
            } finally {
                hint.cancel()
                // Only the read that still owns the line may hide it; an abandoned one answers
                // late, and clearing here then would hide the hint of the newer read.
                if (generation == previewGeneration) previewReading.value = false
            }
        }
    }

    fun onDownload() {
        startDownload(mode.value, selectedPlaylistIds = null)
    }

    /** Downloads the audio track of the current link even while the screen is in video mode. */
    fun onDownloadAudio() {
        startDownload(HomeMode.AUDIO, selectedPlaylistIds = null)
    }

    /** Reopens the playlist selection dialog for the currently resolved playlist. */
    fun onOpenPlaylistPicker() {
        val playlist = (preview.value as? ResolvedLink.Playlist)?.playlist ?: return
        if (playlist.entries.isEmpty()) return
        playlistPicker.value = playlist
        if (selectedPlaylistEntryIds.value.isEmpty()) {
            selectedPlaylistEntryIds.value = playlist.entries.map { it.sourceId }.toSet()
        }
    }

    /** Closes the playlist selection dialog without starting a download. */
    fun onDismissPlaylistPicker() {
        playlistPicker.value = null
    }

    /** Toggles whether one track from the detected playlist will be downloaded. */
    fun onTogglePlaylistEntry(sourceId: String) {
        val current = selectedPlaylistEntryIds.value
        selectedPlaylistEntryIds.value = if (sourceId in current) {
            current - sourceId
        } else {
            current + sourceId
        }
    }

    /** Marks every track in the detected playlist for download. */
    fun onSelectAllPlaylistEntries() {
        val playlist = playlistPicker.value ?: return
        selectedPlaylistEntryIds.value = playlist.entries.map { it.sourceId }.toSet()
    }

    /** Unchecks every track in the detected playlist. */
    fun onClearPlaylistSelection() {
        selectedPlaylistEntryIds.value = emptySet()
    }

    /** Downloads only the tracks checked in the playlist dialog. */
    fun onDownloadSelectedPlaylistEntries() {
        val playlist = playlistPicker.value ?: return
        val selected = selectedPlaylistEntryIds.value
        if (selected.isEmpty()) return
        val allIds = playlist.entries.map { it.sourceId }.toSet()
        val chosenIds = if (selected.containsAll(allIds)) null else selected
        startDownload(mode.value, selectedPlaylistIds = chosenIds)
    }

    /** Downloads every track in the detected playlist directly. */
    fun onDownloadAllPlaylistEntries() {
        startDownload(mode.value, selectedPlaylistIds = null)
    }

    private fun startDownload(
        medium: HomeMode,
        selectedPlaylistIds: Set<String>?,
    ) {
        val target = url.value.trim()
        if (target.isEmpty()) {
            rejection.value = "Pega un enlace primero"
            return
        }
        // The medium decides what the download produces, and the quality the user pinned travels
        // with it: an audio download never asks for a video format, and a video one never falls
        // back to the sound.
        val quality = if (medium == HomeMode.VIDEO) selectedVideoQuality() else null
        val subtitle = if (medium == HomeMode.VIDEO && settings.current().downloadSubtitles) {
            chosenSubtitleLanguage.value
        } else {
            null
        }
        viewModelScope.launch {
            duplicateStep.value = DuplicateStep.CONFIRM
            when (
                val result = repository.start(
                    url = target,
                    sourceStreamId = if (medium == HomeMode.AUDIO) chosenStreamId.value else null,
                    outputType = medium.outputType,
                    videoQuality = quality,
                    subtitleLanguage = subtitle,
                    selectedPlaylistEntryIds = selectedPlaylistIds,
                )
            ) {
                is StartDownload.Started -> {
                    url.value = ""
                    rejection.value = null
                    sessionNotice.value = null
                    sessionService.value = null
                    playlistPicker.value = null
                    selectedPlaylistEntryIds.value = emptySet()
                    // The card above and the running download card would say the same thing; the
                    // running one is the truth from now on.
                    previewGeneration++
                    previewJob?.cancel()
                    preview.value = null
                    previewReading.value = false
                    chosenStreamId.value = null
                    chosenVideoQualityId.value = null
                    chosenSubtitleLanguage.value = null
                    subtitles.value = emptyList()
                    subtitlesListed.value = false
                    subtitlesLoading.value = false
                    subtitlesJob?.cancel()
                }

                is StartDownload.Rejected -> rejection.value = result.reason
            }
        }
    }

    /**
     * Stores the jar the user picked for the service the link needs.
     *
     * The jar goes only to the service the notice named, never to another one. A jar that was
     * accepted makes the link read again, so the user sees whether the session worked instead of
     * having to guess. A jar that was rejected says why and keeps the offer on screen: the file
     * the user picked was wrong, not the link.
     */
    fun onImportCookies(text: String?) {
        val service = sessionService.value ?: return
        if (text == null) {
            sessionNotice.value = "No se pudo leer el archivo"
            return
        }
        when (val result = cookies.import(service, text)) {
            is CookieImport.Imported -> onUrlChange(url.value)
            CookieImport.NotNetscape -> sessionNotice.value = "Ese archivo no es un cookies.txt en formato Netscape"
            CookieImport.Empty -> sessionNotice.value = "El archivo no contenía cookies"
            is CookieImport.Failed -> sessionNotice.value = result.reason
        }
    }

    fun onFormatChange(format: AudioFormat) {
        settings.setFormat(format)
    }

    fun onQualityChange(quality: AudioQuality) {
        settings.setQuality(quality)
    }

    /** Pins the source stream the next download must use, or null to let the engine choose. */
    fun onStreamChange(streamId: String?) {
        chosenStreamId.value = streamId
    }

    /** Switches the screen between the audio and the video section. */
    fun onModeChange(mode: HomeMode) {
        this.mode.value = mode
    }

    /** Pins the video quality the next download must use. */
    fun onVideoQualityChange(quality: VideoQuality) {
        chosenVideoQualityId.value = quality.formatId
    }

    /**
     * Asks the source which subtitle languages the current link has.
     *
     * The listing is a second read of the source, so it only happens when the user asks for it.
     * With the setting off, or with no link in the field, there is nothing to ask about.
     */
    fun onListSubtitles() {
        if (!settings.current().downloadSubtitles) return
        val target = url.value.trim()
        if (target.isEmpty()) return
        val generation = previewGeneration
        subtitlesLoading.value = true
        subtitlesJob?.cancel()
        subtitlesJob = viewModelScope.launch {
            try {
                val listed = try {
                    repository.listSubtitles(target)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    if (generation == previewGeneration) {
                        rejection.value = error.message ?: "No se pudieron listar los subtítulos"
                    }
                    null
                }
                // An abandoned listing answers late, after the link changed under it; its tracks
                // belong to the old link and must not be shown under the new one.
                if (generation == previewGeneration && listed != null) {
                    subtitles.value = listed
                    subtitlesListed.value = true
                }
            } finally {
                if (generation == previewGeneration) subtitlesLoading.value = false
            }
        }
    }

    /** Pins the subtitle language the next video download embeds, or null for none. */
    fun onSubtitleChange(language: String?) {
        chosenSubtitleLanguage.value = language
    }

    /**
     * The quality the download asks for right now.
     *
     * It is read from the link and the pinned choice instead of from the screen state, so the
     * download always carries the quality the user just picked: the state the screen draws is
     * one step behind the click that changed it.
     */
    private fun selectedVideoQuality(): VideoQuality? {
        val offered = selectVideoQualities(
            reported = preview.value.videoQualities(),
            cap = settings.current().resolutionCap,
        )
        return offered.firstOrNull { it.formatId == chosenVideoQualityId.value } ?: offered.firstOrNull()
    }

    /** The user said yes to downloading a song that is already in the collection. */
    fun onDuplicateConfirmed() {
        if (uiState.value.duplicate == null) return
        duplicateStep.value = DuplicateStep.CHOOSE
    }

    /** Answers the duplicate question that is on screen. */
    fun onDuplicateAction(resolution: DuplicateResolution) {
        uiState.value.duplicate?.let { repository.resolveDuplicate(it.id, resolution) }
        duplicateStep.value = DuplicateStep.CONFIRM
    }

    /** The user closed the question without choosing; the attempt stops where it is. */
    fun onDuplicateDismissed() {
        onDuplicateAction(DuplicateResolution.CANCEL)
    }

    /** Stops the download the screen is following, if there is one. */
    fun onCancel() {
        uiState.value.current?.let { repository.cancel(it.id) }
    }
}

/** The latest download of the active section and its live progress. */
private data class ActiveDownload(
    val download: Download?,
    val progress: Float,
    val mode: HomeMode,
)

/** The two messages the screen carries about the link the user pasted. */
private data class Notices(
    val rejection: String?,
    val session: String?,
    val service: CookieStoreId?,
)

/** What the link was read as, and what the user pinned on it. */
private data class PreviewState(
    val source: ResolvedLink?,
    val reading: Boolean,
    val streamId: String?,
    val qualityId: String?,
)

/** The playlist selection dialog state. */
private data class PlaylistDialogState(
    val playlist: ResolvedPlaylist?,
    val selectedIds: Set<String>,
)

/** The subtitles the link was asked about, and the language the user pinned. */
private data class SubtitleState(
    val tracks: List<SubtitleTrack>,
    val listed: Boolean,
    val loading: Boolean,
    val selected: String?,
)

/**
 * The video qualities a link really has.
 *
 * A list has no formats of its own: the engine reports them one entry at a time, so a list
 * offers no quality to pin.
 */
private fun ResolvedLink?.videoQualities(): List<VideoQuality> =
    (this as? ResolvedLink.Track)?.source?.videoQualities.orEmpty()

/**
 * How long the field waits before asking the source what the link points at.
 *
 * Long enough that a link being typed is not read letter by letter, short enough that it feels
 * like the card answers the paste.
 */
private const val PREVIEW_DEBOUNCE_MILLIS = 600L

/**
 * How long a read may take before the screen admits it is still working.
 *
 * The engine starts on the first read of a process, which can take half a minute; below this
 * threshold the card usually arrives on its own and a line would only flicker.
 */
private const val PREVIEW_HINT_MILLIS = 1_000L
