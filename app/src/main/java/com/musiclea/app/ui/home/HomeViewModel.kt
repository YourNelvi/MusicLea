package com.musiclea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.DownloadEngineException
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.ResolvedLink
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
    val options: DownloadOptions = DownloadOptions(),
    val preview: ResolvedLink? = null,
    val previewReading: Boolean = false,
    /** The source stream the user pinned for the next download, or null for the best one. */
    val chosenStreamId: String? = null,
    /** The duplicate the next download is waiting on, if any. */
    val duplicate: DuplicateDecision? = null,
    /** Which of the two questions about [duplicate] the screen is asking. */
    val duplicateStep: DuplicateStep = DuplicateStep.CONFIRM,
)

/** The two questions a duplicate asks: download again, then what to do with the old copy. */
enum class DuplicateStep {
    CONFIRM,
    CHOOSE,
}

class HomeViewModel(
    private val repository: DownloadRepository,
    private val settings: DownloadSettings,
) : ViewModel() {

    private val url = MutableStateFlow("")
    private val rejection = MutableStateFlow<String?>(null)
    private val sessionNotice = MutableStateFlow<String?>(null)
    private val preview = MutableStateFlow<ResolvedLink?>(null)
    private val previewReading = MutableStateFlow(false)
    private val chosenStreamId = MutableStateFlow<String?>(null)
    private val duplicateStep = MutableStateFlow(DuplicateStep.CONFIRM)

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
        combine(rejection, sessionNotice) { rejected, session -> Notices(rejected, session) }

    /** The read the current link asked for, cancelled when the link changes under it. */
    private var previewJob: Job? = null

    /**
     * The generation of the link whose read owns the line and the card.
     *
     * A cancelled read answers when the engine's blocking call returns, which can be long after
     * the next read started. Without this, that late answer would clear a hint it no longer owns.
     */
    private var previewGeneration = 0

    private val screen = combine(
        url,
        notices,
        repository.observeDownloads(),
        repository.observeProgress(),
        settings.options,
    ) { url, notices, downloads, progress, options ->
        val current = downloads.firstOrNull()
        HomeUiState(
            url = url,
            current = current,
            progress = current?.let { progress[it.id] } ?: 0f,
            rejection = notices.rejection,
            sessionNotice = notices.session,
            options = options,
        )
    }

    val uiState: StateFlow<HomeUiState> =
        combine(screen, preview, previewReading, chosenStreamId, duplicatePrompt) {
                state,
                source,
                reading,
                stream,
                prompt,
            ->
            state.copy(
                preview = source,
                previewReading = reading,
                chosenStreamId = stream,
                duplicate = prompt.first,
                duplicateStep = prompt.second,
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
        // The card belongs to the link it was read from. Dropping it here means a title from the
        // previous link is never shown under a new one while the new read is still in flight.
        preview.value = null
        previewReading.value = false
        // The stream belonged to the previous link's format list.
        chosenStreamId.value = null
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
                    if (generation == previewGeneration) sessionNotice.value = notice
                    null
                }
                // An abandoned read answers late, after the link changed under it; its track
                // belongs to the old link and must not be shown under the new one.
                if (generation == previewGeneration) {
                    preview.value = resolved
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
        val target = url.value.trim()
        if (target.isEmpty()) {
            rejection.value = "Paste a link first"
            return
        }
        viewModelScope.launch {
            duplicateStep.value = DuplicateStep.CONFIRM
            when (val result = repository.start(target, chosenStreamId.value)) {
                is StartDownload.Started -> {
                    rejection.value = null
                    // The card above and the running download card would say the same thing; the
                    // running one is the truth from now on.
                    previewGeneration++
                    previewJob?.cancel()
                    preview.value = null
                    previewReading.value = false
                    chosenStreamId.value = null
                }

                is StartDownload.Rejected -> rejection.value = result.reason
            }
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

/** The two messages the screen carries about the link the user pasted. */
private data class Notices(
    val rejection: String?,
    val session: String?,
)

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
