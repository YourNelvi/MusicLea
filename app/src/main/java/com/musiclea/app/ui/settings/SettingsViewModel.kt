package com.musiclea.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.BandwidthLimit
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.sharedSessionStoresFor
import com.musiclea.app.domain.engine.CookieStoreStatus
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.LyricsMode
import com.musiclea.app.domain.engine.MaxConcurrentDownloads
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.engine.ResolutionCap
import com.musiclea.app.domain.engine.ResultNotifications
import com.musiclea.app.domain.engine.cookieStoreIdFor
import com.musiclea.app.domain.model.Download
import com.musiclea.app.domain.model.DownloadState
import com.musiclea.app.domain.repository.DownloadRepository
import com.musiclea.app.domain.session.AuthMethod
import com.musiclea.app.domain.session.AuthStatus
import com.musiclea.app.domain.session.OAuthProviders
import com.musiclea.app.domain.session.SessionState
import com.musiclea.app.domain.session.WebLoginProviders
import com.musiclea.app.domain.session.sessionStateFor
import com.musiclea.app.domain.session.sessionStatusFromFailure
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One platform section: what the app knows about its session and what can be done with it.
 *
 * The status and the method are kept apart because they answer different questions: the method
 * says how the platform would be reached, the status says how that method is doing. The labels
 * are what the screen shows, so the rest of the app never has to know how they are worded.
 */
data class AccountUiState(
    val id: CookieStoreId,
    val label: String,
    val status: AuthStatus,
    val method: AuthMethod,
    val statusLabel: String,
    val methodLabel: String,
    val cookieCount: Int,
    /** Whether there is a jar to replace, validate or delete. */
    val hasJar: Boolean,
    /** Whether the platform really offers an official account connection. */
    val oauthSupported: Boolean,
    /** Whether the app can open an in-app WebView login for this platform. */
    val webLoginSupported: Boolean = false,
)

data class SettingsUiState(
    val engineVersion: String? = null,
    val isUpdating: Boolean = false,
    val message: String? = null,
    val downloadOptions: DownloadOptions = DownloadOptions(),
    val accounts: List<AccountUiState> = defaultAccounts(),
    val sessionMessage: String? = null,
    val temporaryStorageBytes: Long = 0L,
    val recentFailures: List<String> = emptyList(),
)

/** The cookie facts and the failed attempts, joined so the screen's state stays one `combine`. */
private data class SessionUi(
    val status: Map<CookieStoreId, CookieStoreStatus>,
    val message: String?,
    val downloads: List<Download>,
)

class SettingsViewModel(
    private val engine: DownloadEngine,
    private val settings: DownloadSettings,
    private val cookies: CookieStore,
    private val repository: DownloadRepository,
) : ViewModel() {

    private val version = MutableStateFlow(engine.version())
    private val updating = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val cookieStatus = MutableStateFlow(initialCookieStatus())
    private val sessionMessage = MutableStateFlow<String?>(null)
    private val tempStorageBytes = MutableStateFlow(0L)

    init {
        refreshTemporaryStorage()
    }

    fun refreshTemporaryStorage() {
        viewModelScope.launch {
            tempStorageBytes.value = repository.temporaryStorageBytes()
        }
    }

    fun onClearTemporaryStorage() {
        viewModelScope.launch {
            val freed = repository.clearTemporaryStorage()
            tempStorageBytes.value = repository.temporaryStorageBytes()
            val mb = freed / (1024.0 * 1024.0)
            message.value = if (freed > 0L) {
                "Se liberaron ${"%.1f".format(mb)} MB de temporales"
            } else {
                "No había archivos temporales para limpiar"
            }
        }
    }

    private val sessions = combine(
        cookieStatus,
        sessionMessage,
        repository.observeDownloads(),
    ) { status, note, downloads ->
        SessionUi(status = status, message = note, downloads = downloads)
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(version, updating, message, settings.options, combine(sessions, tempStorageBytes, ::Pair)) {
                version, updating, message, options, (session, tempBytes) ->
            SettingsUiState(
                engineVersion = version,
                isUpdating = updating,
                message = message,
                downloadOptions = options,
                accounts = accountsFrom(session.status, session.downloads),
                sessionMessage = session.message,
                temporaryStorageBytes = tempBytes,
                recentFailures = session.downloads
                    .filter { it.state == DownloadState.FAILED && !it.errorMessage.isNullOrBlank() }
                    .take(5)
                    .map { "${it.title}: ${it.errorMessage}" },
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = SettingsUiState(
                engineVersion = version.value,
                downloadOptions = settings.current(),
                accounts = accountsFrom(cookieStatus.value, emptyList()),
            ),
        )

    private fun initialCookieStatus(): Map<CookieStoreId, CookieStoreStatus> =
        CookieStoreId.entries.associateWith(cookies::status)

    private fun refreshCookieStatus(id: CookieStoreId) {
        cookieStatus.update { it + (id to cookies.status(id)) }
    }

    fun onFormatChange(format: AudioFormat) {
        settings.setFormat(format)
    }

    fun onQualityChange(quality: AudioQuality) {
        settings.setQuality(quality)
    }

    fun onAskQualityChange(ask: Boolean) {
        settings.setAskQualityOnPaste(ask)
    }

    fun onEmbedCoverChange(embed: Boolean) {
        settings.setEmbedCover(embed)
    }

    fun onCropCoverChange(crop: Boolean) {
        settings.setCropCover(crop)
    }

    fun onCleanJunkTagsChange(clean: Boolean) {
        settings.setCleanJunkTags(clean)
    }

    fun onCleanTitleChange(clean: Boolean) {
        settings.setCleanTitle(clean)
    }

    fun onCleanFileNameChange(clean: Boolean) {
        settings.setCleanFileName(clean)
    }

    fun onDuplicatePolicyChange(policy: DuplicatePolicy) {
        settings.setDuplicatePolicy(policy)
    }

    fun onFolderLayoutChange(layout: FolderLayout) {
        settings.setFolderLayout(layout)
    }

    fun onAudioFolderChange(folder: String) {
        settings.setAudioFolder(folder)
    }

    fun onVideoFolderChange(folder: String) {
        settings.setVideoFolder(folder)
    }

    fun onNamePatternChange(pattern: NamePattern) {
        settings.setNamePattern(pattern)
    }

    /** The resolution a video download never goes over. */
    fun onResolutionCapChange(cap: ResolutionCap) {
        settings.setResolutionCap(cap)
    }

    /** How many downloads may run at the same time. */
    fun onMaxConcurrentDownloadsChange(value: MaxConcurrentDownloads) {
        settings.setMaxConcurrentDownloads(value)
    }

    fun onBandwidthLimitChange(limit: BandwidthLimit) {
        settings.setBandwidthLimit(limit)
    }

    /** Whether downloads are restricted to Wi-Fi / unmetered networks. */
    fun onWifiOnlyChange(enabled: Boolean) {
        settings.setWifiOnly(enabled)
    }

    fun onChargingOnlyChange(enabled: Boolean) {
        settings.setChargingOnly(enabled)
    }

    fun onResumeInterruptedChange(enabled: Boolean) {
        settings.setResumeInterrupted(enabled)
    }

    fun onResultNotificationsChange(mode: ResultNotifications) {
        settings.setResultNotifications(mode)
    }

    /** Whether the video section offers the subtitles a link has and embeds the picked one. */
    fun onDownloadSubtitlesChange(enabled: Boolean) {
        settings.setDownloadSubtitles(enabled)
    }

    /** Whether downloaded songs automatically fetch and embed lyrics. */
    fun onEmbedLyricsChange(enabled: Boolean) {
        settings.setEmbedLyrics(enabled)
    }

    fun onSaveLrcFileChange(enabled: Boolean) {
        settings.setSaveLrcFile(enabled)
    }

    /** Preferred lyrics format when fetching or embedding lyrics. */
    fun onLyricsModeChange(mode: LyricsMode) {
        settings.setLyricsMode(mode)
    }

    /**
     * Stores the cookie jar the user picked for [id].
     *
     * A null text means the picker could not read the file, or the file is larger than any jar
     * could be. The screen says so instead of appearing to ignore the tap. Only the selected
     * service's jar is replaced; the other services keep theirs.
     */
    fun onImportCookies(id: CookieStoreId, text: String?) {
        val targets = sharedSessionStoresFor(id)
        sessionMessage.value = if (text == null) {
            "No se pudo leer el archivo"
        } else {
            val primary = cookies.import(id, text)
            if (primary is CookieImport.Imported) {
                targets.filter { it != id }.forEach { sibling -> cookies.import(sibling, text) }
            }
            when (primary) {
                is CookieImport.Imported -> "${primary.count} cookies importadas"
                CookieImport.NotNetscape -> "Ese archivo no es un cookies.txt en formato Netscape"
                CookieImport.Empty -> "El archivo no contenía cookies"
                is CookieImport.Failed -> primary.reason
            }
        }
        targets.forEach(::refreshCookieStatus)
    }

    /**
     * Reads the stored jar of [id] again and says whether the engine can use it.
     *
     * The check is about the file, not about the session inside it: a jar can parse perfectly and
     * still hold a session the platform refuses. That is what the failed attempts are for.
     */
    fun onValidateCookies(id: CookieStoreId) {
        val status = cookies.status(id)
        refreshCookieStatus(id)
        sessionMessage.value = when {
            !status.exists -> "No hay cookies para validar"
            status.formatValid == true -> "El archivo de cookies es válido"
            else -> "No se puede leer el archivo de cookies"
        }
    }

    /** Forgets the stored jar of [id], so its next request goes back to being anonymous. */
    fun onClearCookies(id: CookieStoreId) {
        val removed = cookies.clear(id)
        refreshCookieStatus(id)
        sessionMessage.value = if (removed) "Cookies eliminadas" else "No se pudieron eliminar las cookies"
    }

    /**
     * Asks the engine to update itself.
     *
     * The update reaches out to the internet, so it can fail for reasons that have nothing to do
     * with the app. The reason is shown instead of a silent failure.
     */
    fun onUpdateEngine() {
        // The flag is raised before the coroutine starts, so a second tap while the update is
        // still queued cannot start a second one.
        if (updating.value) return
        updating.value = true
        message.value = null
        viewModelScope.launch {
            message.value = when (val result = engine.update()) {
                EngineUpdate.Updated -> {
                    version.value = engine.version()
                    "El motor de descargas se actualizó"
                }

                EngineUpdate.AlreadyCurrent -> "El motor de descargas ya está actualizado"
                is EngineUpdate.Failed -> result.reason
            }
            updating.value = false
        }
    }
}

/**
 * Reads what every platform knows about its session.
 *
 * The jar says whether a session is there and whether it can be read. The failed attempts say
 * whether the platform refused it: a failure that names an expired or invalid session belongs to
 * the service its link belongs to, and it only counts while the jar is the same one that failed.
 */
private fun accountsFrom(
    statuses: Map<CookieStoreId, CookieStoreStatus>,
    downloads: List<Download>,
): List<AccountUiState> = CookieStoreId.entries.map { id ->
    val status = statuses[id] ?: CookieStoreStatus.absent(id)
    val state = sessionStateFor(status)
    val refused = refusedStatus(id, status, downloads)
    val effective = if (refused == null) state else state.copy(status = refused)
    AccountUiState(
        id = id,
        label = id.displayName,
        status = effective.status,
        method = effective.method,
        statusLabel = statusLabel(effective),
        methodLabel = effective.method.name,
        cookieCount = status.cookieCount,
        hasJar = status.exists,
        oauthSupported = OAuthProviders.enabled.contains(id),
        webLoginSupported = WebLoginProviders.isSupported(id),
    )
}

/**
 * What the last failed attempt said about the session of one service.
 *
 * The attempt belongs to the service its link belongs to, and it only speaks for the jar that was
 * there when it failed: a jar imported afterwards is a new session, and the old failure says
 * nothing about it.
 */
private fun refusedStatus(
    id: CookieStoreId,
    status: CookieStoreStatus,
    downloads: List<Download>,
): AuthStatus? = downloads
    .asSequence()
    .filter { it.state == DownloadState.FAILED }
    .filter { cookieStoreIdFor(it.sourceUrl) == id }
    .filter { status.importedAtEpochMillis == null || it.createdAt >= status.importedAtEpochMillis }
    .maxByOrNull { it.createdAt }
    ?.let { sessionStatusFromFailure(it.errorMessage) }

/** The sentence the screen shows for a session state. */
private fun statusLabel(state: SessionState): String = when (state.status) {
    AuthStatus.NOT_CONFIGURED -> "Sin sesión configurada"
    AuthStatus.CONNECTED ->
        if (state.method == AuthMethod.OAUTH) "Cuenta conectada" else "Cookies importadas"
    AuthStatus.EXPIRED -> "La sesión puede haber expirado"
    AuthStatus.INVALID -> "Sesión no válida"
    AuthStatus.UNSUPPORTED -> "Autenticación no compatible"
}

/** The platforms before anything was read, so the screen has a row for each one right away. */
private fun defaultAccounts(): List<AccountUiState> = accountsFrom(emptyMap(), emptyList())
