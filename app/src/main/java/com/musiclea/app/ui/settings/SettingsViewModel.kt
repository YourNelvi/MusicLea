package com.musiclea.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.CookieImport
import com.musiclea.app.domain.engine.CookieStore
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.DownloadEngine
import com.musiclea.app.domain.engine.DownloadOptions
import com.musiclea.app.domain.engine.DuplicatePolicy
import com.musiclea.app.domain.engine.EngineUpdate
import com.musiclea.app.domain.engine.FolderLayout
import com.musiclea.app.domain.engine.NamePattern
import com.musiclea.app.domain.settings.DownloadSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One service row: which store it is and how many cookies it holds. */
data class CookieServiceUiState(
    val id: CookieStoreId,
    val label: String,
    val cookieCount: Int,
)

data class SettingsUiState(
    val engineVersion: String? = null,
    val isUpdating: Boolean = false,
    val message: String? = null,
    val downloadOptions: DownloadOptions = DownloadOptions(),
    val cookieServices: List<CookieServiceUiState> = CookieStoreId.entries.map {
        CookieServiceUiState(id = it, label = it.displayName, cookieCount = 0)
    },
    val cookieMessage: String? = null,
)

/** The cookie facts, joined so the screen's state stays a single `combine`. */
private data class CookieUi(val counts: Map<CookieStoreId, Int>, val message: String?)

class SettingsViewModel(
    private val engine: DownloadEngine,
    private val settings: DownloadSettings,
    private val cookies: CookieStore,
) : ViewModel() {

    private val version = MutableStateFlow(engine.version())
    private val updating = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val cookieCounts = MutableStateFlow(initialCookieCounts())
    private val cookieMessage = MutableStateFlow<String?>(null)

    private val cookieState = combine(cookieCounts, cookieMessage) { counts, message ->
        CookieUi(counts = counts, message = message)
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(version, updating, message, settings.options, cookieState) {
                version, updating, message, options, cookie ->
            SettingsUiState(
                engineVersion = version,
                isUpdating = updating,
                message = message,
                downloadOptions = options,
                cookieServices = cookieServicesFrom(cookie.counts),
                cookieMessage = cookie.message,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = SettingsUiState(
                engineVersion = version.value,
                downloadOptions = settings.current(),
                cookieServices = cookieServicesFrom(cookieCounts.value),
            ),
        )

    private fun initialCookieCounts(): Map<CookieStoreId, Int> =
        CookieStoreId.entries.associateWith(cookies::count)

    private fun cookieServicesFrom(counts: Map<CookieStoreId, Int>): List<CookieServiceUiState> =
        CookieStoreId.entries.map { id ->
            CookieServiceUiState(
                id = id,
                label = id.displayName,
                cookieCount = counts[id] ?: 0,
            )
        }

    private fun refreshCookieCount(id: CookieStoreId) {
        cookieCounts.update { it + (id to cookies.count(id)) }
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

    fun onNamePatternChange(pattern: NamePattern) {
        settings.setNamePattern(pattern)
    }

    /**
     * Stores the cookie jar the user picked for [id].
     *
     * A null text means the picker could not read the file, or the file is larger than any jar
     * could be. The screen says so instead of appearing to ignore the tap. Only the selected
     * service's jar is replaced; the other services keep theirs.
     */
    fun onImportCookies(id: CookieStoreId, text: String?) {
        cookieMessage.value = if (text == null) {
            "The file could not be read"
        } else {
            when (val result = cookies.import(id, text)) {
                is CookieImport.Imported -> "${result.count} cookies imported"
                CookieImport.NotNetscape -> "That file is not a Netscape cookies.txt"
                CookieImport.Empty -> "The file held no cookies"
                is CookieImport.Failed -> result.reason
            }
        }
        refreshCookieCount(id)
    }

    /** Forgets the stored jar of [id], so its next request goes back to being anonymous. */
    fun onClearCookies(id: CookieStoreId) {
        cookies.clear(id)
        refreshCookieCount(id)
        cookieMessage.value = "Cookies removed"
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
                    "The download engine was updated"
                }

                EngineUpdate.AlreadyCurrent -> "The download engine is already up to date"
                is EngineUpdate.Failed -> result.reason
            }
            updating.value = false
        }
    }
}
