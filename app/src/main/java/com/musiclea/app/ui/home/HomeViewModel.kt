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
import com.musiclea.app.domain.engine.sharedSessionStoresFor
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the user picks the quality/format inside the pre-download sheet in BUSCAR. */
enum class SearchFormatSelection {
    AUTOMATIC,
    CUSTOM,
}

/** Configuration sheet shown before downloading when a link is resolved in BUSCAR. */
data class SearchConfigSheetState(
    val visible: Boolean = false,
    val downloadType: HomeMode = HomeMode.VIDEO,
    val formatSelection: SearchFormatSelection = SearchFormatSelection.AUTOMATIC,
    val embedSubtitles: Boolean = false,
)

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
    /** How many duplicate questions are waiting, the one on screen included. */
    val duplicateWaiting: Int = 0,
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
    /** Pre-download configuration sheet shown for resolved links in BUSCAR. */
    val searchConfigSheet: SearchConfigSheetState = SearchConfigSheetState(),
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

    private val drafts = MutableStateFlow(
        mapOf(
            HomeMode.AUDIO to ModeDraft(),
            HomeMode.VIDEO to ModeDraft(),
        ),
    )
    private val duplicateStep = MutableStateFlow(DuplicateStep.CONFIRM)
    private val playlistPicker = MutableStateFlow<ResolvedPlaylist?>(null)
    private val selectedPlaylistEntryIds = MutableStateFlow<Set<String>>(emptySet())
    private val searchConfigSheet = MutableStateFlow(SearchConfigSheetState())

    /** Which kind of download the screen is set up for. */
    private val mode = MutableStateFlow(HomeMode.AUDIO)

    private val duplicatePrompt =
        combine(repository.observeDecisions(), duplicateStep) { waiting, step ->
            Triple(waiting.firstOrNull(), step, waiting.size)
        }

    private val previewJobs = mutableMapOf<HomeMode, Job>()
    private val subtitlesJobs = mutableMapOf<HomeMode, Job>()
    private val previewGenerations = mutableMapOf(
        HomeMode.AUDIO to 0,
        HomeMode.VIDEO to 0,
    )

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
        drafts,
        activeDownload,
        settings.options,
        duplicatePrompt,
        playlistPicker,
    ) { allDrafts, active, options, prompt, playlist ->
        val draft = allDrafts.getValue(active.mode)
        val offered = selectVideoQualities(
            reported = draft.preview.videoQualities(),
            cap = options.resolutionCap,
        )
        val selectedQuality = offered.firstOrNull { it.formatId == draft.chosenVideoQualityId }
            ?: offered.firstOrNull()
        HomeUiState(
            url = draft.url,
            current = active.download,
            progress = active.progress,
            rejection = draft.rejection,
            sessionNotice = draft.sessionNotice,
            sessionService = draft.sessionService,
            sessionNeedsReauth = draft.sessionService?.let { cookies.status(it).exists } == true,
            options = options,
            preview = draft.preview,
            previewReading = draft.previewReading,
            chosenStreamId = draft.chosenStreamId,
            duplicate = prompt.first,
            duplicateStep = prompt.second,
            duplicateWaiting = prompt.third,
            mode = active.mode,
            videoQualities = offered,
            selectedVideoQuality = selectedQuality,
            subtitles = draft.subtitles,
            selectedSubtitleLanguage = draft.chosenSubtitleLanguage,
            subtitlesListed = draft.subtitlesListed,
            subtitlesLoading = draft.subtitlesLoading,
            playlistPicker = playlist,
        )
    }

    val uiState: StateFlow<HomeUiState> =
        combine(screen, selectedPlaylistEntryIds, searchConfigSheet) { state, selectedIds, sheet ->
            state.copy(
                selectedPlaylistEntryIds = selectedIds,
                searchConfigSheet = if (state.mode == HomeMode.VIDEO) sheet else SearchConfigSheetState(),
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = HomeUiState(options = settings.current()),
        )

    private fun currentDraft(targetMode: HomeMode = mode.value): ModeDraft =
        drafts.value.getValue(targetMode)

    private fun updateDraft(targetMode: HomeMode, transform: (ModeDraft) -> ModeDraft) {
        drafts.update { current ->
            current + (targetMode to transform(current.getValue(targetMode)))
        }
    }

    fun onUrlChange(value: String) {
        val targetMode = mode.value
        val nextGeneration = (previewGenerations[targetMode] ?: 0) + 1
        previewGenerations[targetMode] = nextGeneration
        previewJobs.remove(targetMode)?.cancel()
        subtitlesJobs.remove(targetMode)?.cancel()
        playlistPicker.value = null
        selectedPlaylistEntryIds.value = emptySet()
        if (targetMode == HomeMode.VIDEO) {
            searchConfigSheet.value = SearchConfigSheetState()
        }

        updateDraft(targetMode) {
            ModeDraft(url = value)
        }

        if (value.isBlank()) return
        previewJobs[targetMode] = viewModelScope.launch {
            delay(PREVIEW_DEBOUNCE_MILLIS)
            val hint = launch {
                delay(PREVIEW_HINT_MILLIS)
                if (previewGenerations[targetMode] == nextGeneration) {
                    updateDraft(targetMode) { it.copy(previewReading = true) }
                }
            }
            try {
                val resolved = try {
                    repository.preview(value)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    val notice = (error as? DownloadEngineException)
                        ?.takeIf { it.code?.needsSession == true }
                        ?.message
                    if (previewGenerations[targetMode] == nextGeneration) {
                        updateDraft(targetMode) {
                            it.copy(
                                sessionNotice = notice,
                                sessionService = if (notice != null) cookieStoreIdFor(value) else null,
                            )
                        }
                    }
                    null
                }

                if (previewGenerations[targetMode] == nextGeneration) {
                    updateDraft(targetMode) {
                        it.copy(
                            preview = resolved,
                            sessionNotice = if (resolved != null) null else it.sessionNotice,
                        )
                    }
                    if (resolved is ResolvedLink.Playlist && resolved.playlist.entries.isNotEmpty()) {
                        playlistPicker.value = resolved.playlist
                        selectedPlaylistEntryIds.value =
                            resolved.playlist.entries.map { entry -> entry.sourceId }.toSet()
                    } else if (resolved is ResolvedLink.Track && targetMode == HomeMode.VIDEO) {
                        searchConfigSheet.value = SearchConfigSheetState(
                            visible = true,
                            downloadType = HomeMode.VIDEO,
                            formatSelection = SearchFormatSelection.AUTOMATIC,
                            embedSubtitles = false,
                        )
                    }
                }
            } finally {
                hint.cancel()
                if (previewGenerations[targetMode] == nextGeneration) {
                    updateDraft(targetMode) { it.copy(previewReading = false) }
                }
            }
        }
    }

    fun onDownload() {
        startDownload(draftMode = mode.value, outputMedium = mode.value, selectedPlaylistIds = null)
    }

    /** Downloads the audio track of the current link even while the screen is in BUSCAR mode. */
    fun onDownloadAudio() {
        startDownload(draftMode = mode.value, outputMedium = HomeMode.AUDIO, selectedPlaylistIds = null)
    }

    /** Opens the pre-download configuration sheet in BUSCAR mode. */
    fun onOpenSearchConfigSheet() {
        if (mode.value != HomeMode.VIDEO) return
        searchConfigSheet.update { it.copy(visible = true) }
    }

    /** Dismisses the pre-download configuration sheet without starting a download. */
    fun onDismissSearchConfigSheet() {
        searchConfigSheet.update { it.copy(visible = false) }
    }

    /** Switches between Audio and Video inside the BUSCAR pre-download sheet. */
    fun onSearchDownloadTypeChange(type: HomeMode) {
        searchConfigSheet.update { it.copy(downloadType = type) }
    }

    /** Switches between Automática and Personalizada inside the BUSCAR pre-download sheet. */
    fun onSearchFormatSelectionChange(selection: SearchFormatSelection) {
        searchConfigSheet.update { it.copy(formatSelection = selection) }
    }

    /** Toggles whether subtitles are embedded when downloading from the BUSCAR sheet. */
    fun onSearchEmbedSubtitlesChange(enabled: Boolean) {
        searchConfigSheet.update { it.copy(embedSubtitles = enabled) }
        if (enabled && !currentDraft(HomeMode.VIDEO).subtitlesListed) {
            onListSubtitles()
        }
    }

    /** Starts the download using the configuration picked in the BUSCAR sheet. */
    fun onStartConfiguredSearchDownload() {
        val sheet = searchConfigSheet.value
        val draft = currentDraft(HomeMode.VIDEO)
        val isCustom = sheet.formatSelection == SearchFormatSelection.CUSTOM
        val streamId = if (sheet.downloadType == HomeMode.AUDIO && isCustom) {
            draft.chosenStreamId
        } else {
            null
        }
        val videoQuality = if (sheet.downloadType == HomeMode.VIDEO && isCustom) {
            selectedVideoQuality(HomeMode.VIDEO)
        } else {
            null
        }
        val subtitle = if (
            sheet.downloadType == HomeMode.VIDEO &&
            sheet.embedSubtitles &&
            settings.current().downloadSubtitles
        ) {
            draft.chosenSubtitleLanguage
                ?: draft.subtitles.firstOrNull { !it.automatic }?.language
                ?: draft.subtitles.firstOrNull()?.language
        } else {
            null
        }
        startDownloadWithExplicitOptions(
            draftMode = HomeMode.VIDEO,
            outputMedium = sheet.downloadType,
            sourceStreamId = streamId,
            videoQuality = videoQuality,
            subtitleLanguage = subtitle,
            selectedPlaylistIds = null,
        )
    }

    /** Reopens the playlist selection dialog for the currently resolved playlist. */
    fun onOpenPlaylistPicker() {
        val playlist = (currentDraft().preview as? ResolvedLink.Playlist)?.playlist ?: return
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
        startDownload(draftMode = mode.value, outputMedium = mode.value, selectedPlaylistIds = chosenIds)
    }

    /** Downloads every track in the detected playlist directly. */
    fun onDownloadAllPlaylistEntries() {
        startDownload(draftMode = mode.value, outputMedium = mode.value, selectedPlaylistIds = null)
    }

    private fun startDownload(
        draftMode: HomeMode,
        outputMedium: HomeMode,
        selectedPlaylistIds: Set<String>?,
    ) {
        val draft = currentDraft(draftMode)
        val quality = if (outputMedium == HomeMode.VIDEO) selectedVideoQuality(draftMode) else null
        val subtitle = if (outputMedium == HomeMode.VIDEO && settings.current().downloadSubtitles) {
            draft.chosenSubtitleLanguage
        } else {
            null
        }
        startDownloadWithExplicitOptions(
            draftMode = draftMode,
            outputMedium = outputMedium,
            sourceStreamId = if (outputMedium == HomeMode.AUDIO) draft.chosenStreamId else null,
            videoQuality = quality,
            subtitleLanguage = subtitle,
            selectedPlaylistIds = selectedPlaylistIds,
        )
    }

    private fun startDownloadWithExplicitOptions(
        draftMode: HomeMode,
        outputMedium: HomeMode,
        sourceStreamId: String?,
        videoQuality: VideoQuality?,
        subtitleLanguage: String?,
        selectedPlaylistIds: Set<String>?,
    ) {
        val target = currentDraft(draftMode).url.trim()
        if (target.isEmpty()) {
            updateDraft(draftMode) { it.copy(rejection = "Pega un enlace primero") }
            return
        }
        viewModelScope.launch {
            duplicateStep.value = DuplicateStep.CONFIRM
            when (
                val result = repository.start(
                    url = target,
                    sourceStreamId = sourceStreamId,
                    outputType = outputMedium.outputType,
                    videoQuality = videoQuality,
                    subtitleLanguage = subtitleLanguage,
                    selectedPlaylistEntryIds = selectedPlaylistIds,
                )
            ) {
                is StartDownload.Started -> {
                    previewGenerations[draftMode] = (previewGenerations[draftMode] ?: 0) + 1
                    previewJobs.remove(draftMode)?.cancel()
                    subtitlesJobs.remove(draftMode)?.cancel()
                    playlistPicker.value = null
                    selectedPlaylistEntryIds.value = emptySet()
                    if (draftMode == HomeMode.VIDEO) {
                        searchConfigSheet.value = SearchConfigSheetState()
                    }
                    updateDraft(draftMode) { ModeDraft() }
                }

                is StartDownload.Rejected -> {
                    updateDraft(draftMode) { it.copy(rejection = result.reason) }
                }
            }
        }
    }

    /**
     * Stores the jar the user picked for the service the link needs.
     */
    fun onImportCookies(text: String?) {
        val targetMode = mode.value
        val service = currentDraft(targetMode).sessionService ?: return
        if (text == null) {
            updateDraft(targetMode) { it.copy(sessionNotice = "No se pudo leer el archivo") }
            return
        }
        when (val result = cookies.import(service, text)) {
            is CookieImport.Imported -> {
                sharedSessionStoresFor(service)
                    .filter { it != service }
                    .forEach { sibling -> cookies.import(sibling, text) }
                onUrlChange(currentDraft(targetMode).url)
            }
            CookieImport.NotNetscape ->
                updateDraft(targetMode) {
                    it.copy(sessionNotice = "Ese archivo no es un cookies.txt en formato Netscape")
                }
            CookieImport.Empty ->
                updateDraft(targetMode) { it.copy(sessionNotice = "El archivo no contenía cookies") }
            is CookieImport.Failed ->
                updateDraft(targetMode) { it.copy(sessionNotice = result.reason) }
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
        updateDraft(mode.value) { it.copy(chosenStreamId = streamId) }
    }

    /** Switches the screen between MÚSICA and BUSCAR, keeping each tab's link separate. */
    fun onModeChange(mode: HomeMode) {
        this.mode.value = mode
        if (mode == HomeMode.AUDIO) {
            searchConfigSheet.update { it.copy(visible = false) }
        }
    }

    /** Pins the video quality the next download must use. */
    fun onVideoQualityChange(quality: VideoQuality) {
        updateDraft(mode.value) { it.copy(chosenVideoQualityId = quality.formatId) }
    }

    /**
     * Asks the source which subtitle languages the current link has.
     */
    fun onListSubtitles() {
        if (!settings.current().downloadSubtitles) return
        val targetMode = mode.value
        val target = currentDraft(targetMode).url.trim()
        if (target.isEmpty()) return
        val generation = previewGenerations[targetMode] ?: 0
        updateDraft(targetMode) { it.copy(subtitlesLoading = true) }
        subtitlesJobs.remove(targetMode)?.cancel()
        subtitlesJobs[targetMode] = viewModelScope.launch {
            try {
                val listed = try {
                    repository.listSubtitles(target)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    if (previewGenerations[targetMode] == generation) {
                        updateDraft(targetMode) {
                            it.copy(rejection = error.message ?: "No se pudieron listar los subtítulos")
                        }
                    }
                    null
                }
                if (previewGenerations[targetMode] == generation && listed != null) {
                    updateDraft(targetMode) {
                        it.copy(subtitles = listed, subtitlesListed = true)
                    }
                }
            } finally {
                if (previewGenerations[targetMode] == generation) {
                    updateDraft(targetMode) { it.copy(subtitlesLoading = false) }
                }
            }
        }
    }

    /** Pins the subtitle language the next video download embeds, or null for none. */
    fun onSubtitleChange(language: String?) {
        updateDraft(mode.value) { it.copy(chosenSubtitleLanguage = language) }
    }

    private fun selectedVideoQuality(targetMode: HomeMode = mode.value): VideoQuality? {
        val draft = currentDraft(targetMode)
        val offered = selectVideoQualities(
            reported = draft.preview.videoQualities(),
            cap = settings.current().resolutionCap,
        )
        return offered.firstOrNull { it.formatId == draft.chosenVideoQualityId } ?: offered.firstOrNull()
    }

    /** The user said yes to downloading a song that is already in the collection. */
    fun onDuplicateConfirmed() {
        if (uiState.value.duplicate == null) return
        duplicateStep.value = DuplicateStep.CHOOSE
    }

    /**
     * Answers the duplicate question that is on screen.
     *
     * With [applyToAll] the same answer goes to every other question that is waiting, which is what
     * a playlist full of songs already in the collection needs.
     */
    fun onDuplicateAction(resolution: DuplicateResolution, applyToAll: Boolean = false) {
        if (applyToAll) {
            repository.resolveAllDuplicates(resolution)
        } else {
            uiState.value.duplicate?.let { repository.resolveDuplicate(it.id, resolution) }
        }
        duplicateStep.value = DuplicateStep.CONFIRM
    }

    /** The user closed the question without choosing; the attempt stops where it is. */
    fun onDuplicateDismissed(applyToAll: Boolean = false) {
        onDuplicateAction(DuplicateResolution.CANCEL, applyToAll)
    }

    /** Stops the download the screen is following, if there is one. */
    fun onCancel() {
        uiState.value.current?.let { repository.cancel(it.id) }
    }
}

private data class ModeDraft(
    val url: String = "",
    val rejection: String? = null,
    val sessionNotice: String? = null,
    val sessionService: CookieStoreId? = null,
    val preview: ResolvedLink? = null,
    val previewReading: Boolean = false,
    val chosenStreamId: String? = null,
    val chosenVideoQualityId: String? = null,
    val chosenSubtitleLanguage: String? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val subtitlesListed: Boolean = false,
    val subtitlesLoading: Boolean = false,
)

/** The latest download of the active section and its live progress. */
private data class ActiveDownload(
    val download: Download?,
    val progress: Float,
    val mode: HomeMode,
)

private fun ResolvedLink?.videoQualities(): List<VideoQuality> =
    (this as? ResolvedLink.Track)?.source?.videoQualities.orEmpty()

private const val PREVIEW_DEBOUNCE_MILLIS = 600L
private const val PREVIEW_HINT_MILLIS = 1_000L
