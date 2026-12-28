package com.musiclea.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.tooling.preview.Preview
import com.musiclea.app.data.engine.readJarText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiclea.app.R
import com.musiclea.app.domain.engine.AudioFormat
import com.musiclea.app.domain.engine.AudioQuality
import com.musiclea.app.domain.engine.CookieStoreId
import com.musiclea.app.domain.engine.OutputType
import com.musiclea.app.domain.publish.COLLECTION_ROOT
import com.musiclea.app.domain.publish.VIDEO_COLLECTION_ROOT
import com.musiclea.app.domain.publish.isValidMediaFolder
import com.musiclea.app.domain.publish.relativePathFromTreeUri
import com.musiclea.app.domain.session.AuthStatus
import com.musiclea.app.domain.session.WebLoginProviders
import com.musiclea.app.domain.update.UpdateCheckInterval
import com.musiclea.app.ui.session.WebLoginDialog
import com.musiclea.app.ui.components.AudioSettingsPanel
import com.musiclea.app.ui.components.DownloadSettingsActions
import com.musiclea.app.ui.components.GlassChoice
import com.musiclea.app.ui.components.DownloadSettingsPanel
import com.musiclea.app.ui.components.TonalSection
import com.musiclea.app.ui.components.VideoSettingsPanel
import com.musiclea.app.ui.theme.MusicLeaTheme
import com.musiclea.app.ui.update.UpdateUiState
import com.musiclea.app.ui.update.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    updateViewModel: UpdateViewModel,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        state = state,
        downloadActions = DownloadSettingsActions(
            onFormatChange = viewModel::onFormatChange,
            onQualityChange = viewModel::onQualityChange,
            onAskQualityChange = viewModel::onAskQualityChange,
            onEmbedCoverChange = viewModel::onEmbedCoverChange,
            onCropCoverChange = viewModel::onCropCoverChange,
            onCleanJunkTagsChange = viewModel::onCleanJunkTagsChange,
            onCleanTitleChange = viewModel::onCleanTitleChange,
            onCleanFileNameChange = viewModel::onCleanFileNameChange,
            onDuplicatePolicyChange = viewModel::onDuplicatePolicyChange,
            onFolderLayoutChange = viewModel::onFolderLayoutChange,
            onNamePatternChange = viewModel::onNamePatternChange,
            onResolutionCapChange = viewModel::onResolutionCapChange,
            onMaxConcurrentDownloadsChange = viewModel::onMaxConcurrentDownloadsChange,
            onBandwidthLimitChange = viewModel::onBandwidthLimitChange,
            onWifiOnlyChange = viewModel::onWifiOnlyChange,
            onChargingOnlyChange = viewModel::onChargingOnlyChange,
            onResumeInterruptedChange = viewModel::onResumeInterruptedChange,
            onResultNotificationsChange = viewModel::onResultNotificationsChange,
            onDownloadSubtitlesChange = viewModel::onDownloadSubtitlesChange,
            onEmbedLyricsChange = viewModel::onEmbedLyricsChange,
            onSaveLrcFileChange = viewModel::onSaveLrcFileChange,
            onLyricsModeChange = viewModel::onLyricsModeChange,
            onAudioFolderChange = viewModel::onAudioFolderChange,
            onVideoFolderChange = viewModel::onVideoFolderChange,
        ),
        onUpdateEngine = viewModel::onUpdateEngine,
        onImportCookies = viewModel::onImportCookies,
        onValidateCookies = viewModel::onValidateCookies,
        onClearCookies = viewModel::onClearCookies,
        updateState = updateState,
        onEnabledChange = updateViewModel::onEnabledChange,
        onIntervalChange = updateViewModel::onIntervalChange,
        onCheckNow = { updateViewModel.check(force = true) },
        onClearTemporaryStorage = viewModel::onClearTemporaryStorage,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Everything the app can be told, grouped into tonal sheets instead of rows split by lines.
 *
 * This is not a tab: it is pushed from the screen that starts a download, so it opens with a way
 * back. The format and the quality here are the same controls the sheet offers, reading and
 * writing the same stored choice.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    downloadActions: DownloadSettingsActions = DownloadSettingsActions(),
    onUpdateEngine: () -> Unit,
    onImportCookies: (CookieStoreId, String?) -> Unit,
    onValidateCookies: (CookieStoreId) -> Unit,
    onClearCookies: (CookieStoreId) -> Unit,
    updateState: UpdateUiState = UpdateUiState(),
    onEnabledChange: (Boolean) -> Unit = {},
    onIntervalChange: (UpdateCheckInterval) -> Unit = {},
    onCheckNow: () -> Unit = {},
    onClearTemporaryStorage: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var openLicense by remember { mutableStateOf<LicenseEntry?>(null) }
    var importTarget by rememberSaveable { mutableStateOf<CookieStoreId?>(null) }
    var webLoginTarget by rememberSaveable { mutableStateOf<CookieStoreId?>(null) }
    var folderTarget by rememberSaveable { mutableStateOf<OutputType?>(null) }
    var folderError by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val target = folderTarget
        folderTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        val relative = relativePathFromTreeUri(uri.toString())
        if (relative == null || !isValidMediaFolder(relative, target)) {
            folderError = if (target == OutputType.AUDIO) {
                "Elige una carpeta dentro de Music o Download."
            } else {
                "Elige una carpeta dentro de Movies, DCIM o Download."
            }
            return@rememberLauncherForActivityResult
        }
        folderError = null
        when (target) {
            OutputType.AUDIO -> downloadActions.onAudioFolderChange(relative)
            OutputType.VIDEO -> downloadActions.onVideoFolderChange(relative)
        }
    }

    // A jar is a few hundred kilobytes in the user's own export. The read is bounded so a file
    // picked by mistake cannot make the process hold all of it, and the whole import — read plus
    // write — stays off the main thread, because storing the jar is a disk write of that size.
    val cookiePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = importTarget
        importTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readJarText() }
                }.getOrNull()
                onImportCookies(target, text)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Configuración",
                style = MaterialTheme.typography.headlineSmall,
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TonalSection(title = "Descargas") {
                DownloadSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                FolderDestinationRow(
                    title = "Carpeta de música",
                    currentPath = state.downloadOptions.audioFolder,
                    presets = listOf(COLLECTION_ROOT, "Music", "Download"),
                    onSelect = { path ->
                        folderError = null
                        downloadActions.onAudioFolderChange(path)
                    },
                    onPickFolder = {
                        folderTarget = OutputType.AUDIO
                        folderPicker.launch(null)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                FolderDestinationRow(
                    title = "Carpeta de videos",
                    currentPath = state.downloadOptions.videoFolder,
                    presets = listOf(VIDEO_COLLECTION_ROOT, "Movies", "Download"),
                    onSelect = { path ->
                        folderError = null
                        downloadActions.onVideoFolderChange(path)
                    },
                    onPickFolder = {
                        folderTarget = OutputType.VIDEO
                        folderPicker.launch(null)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                folderError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Audio") {
                AudioSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            TonalSection(title = "Video") {
                VideoSettingsPanel(
                    options = state.downloadOptions,
                    actions = downloadActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            TonalSection(title = "Cuentas y sesiones") {
                val connectable = state.accounts.filter { it.oauthSupported }
                val webLoginAccounts = state.accounts.filter { it.webLoginSupported }
                Text(
                    text = "Algunas plataformas piden una sesión iniciada antes de responder. " +
                        "Un archivo cookies.txt exportado desde tu navegador permite que el motor " +
                        "lea esas páginas en lugar de detenerse por edad o verificación anti-bot. " +
                        "Cada plataforma mantiene su propia sesión, así que un archivo importado " +
                        "aquí nunca se usa en otra plataforma, y borrar uno no afecta a los demás. " +
                        "Los archivos se quedan en este dispositivo y nunca se suben a ningún sitio." +
                        when {
                            webLoginAccounts.isNotEmpty() ->
                                " Para " + webLoginAccounts.joinToString { it.label } +
                                    " puedes iniciar sesión directamente desde la app."
                            connectable.isEmpty() ->
                                " No se ofrece conectar cuentas directamente porque ninguna plataforma " +
                                    "publica una forma oficial de autorizar descargas multimedia."
                            else ->
                                " Puedes conectar una cuenta para " +
                                    connectable.joinToString { it.label } + "."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                state.accounts.forEach { account ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(account.label) },
                            supportingContent = {
                                Column {
                                    Text(account.statusLabel)
                                    Text(
                                        text = "Método: ${methodLabelInSpanish(account.methodLabel)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (account.cookieCount > 0) {
                                        Text(
                                            text = "${account.cookieCount} cookies guardadas",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            colors = sectionItemColors(),
                        )
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (account.webLoginSupported) {
                                val needsReauth = account.status == AuthStatus.EXPIRED ||
                                    account.status == AuthStatus.INVALID
                                OutlinedButton(
                                    onClick = { webLoginTarget = account.id },
                                ) {
                                    Text(
                                        when {
                                            needsReauth -> "Iniciar sesión de nuevo"
                                            account.hasJar -> "Reiniciar sesión"
                                            else -> "Iniciar sesión"
                                        },
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    importTarget = account.id
                                    cookiePicker.launch(arrayOf("*/*"))
                                },
                            ) {
                                Text(
                                    if (account.hasJar) {
                                        "Reemplazar cookies.txt"
                                    } else {
                                        "Importar cookies.txt"
                                    },
                                )
                            }
                            if (account.hasJar) {
                                TextButton(onClick = { onValidateCookies(account.id) }) {
                                    Text("Validar formato")
                                }
                                TextButton(onClick = { onClearCookies(account.id) }) {
                                    Text("Eliminar cookies")
                                }
                            }
                        }
                    }
                }
                state.sessionMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Acerca de") {
                ListItem(
                    headlineContent = { Text("Versión") },
                    supportingContent = { Text(appVersion(context)) },
                    colors = sectionItemColors(),
                )
                ListItem(
                    headlineContent = { Text("Paquete") },
                    supportingContent = { Text(context.packageName) },
                    colors = sectionItemColors(),
                )
                ListItem(
                    headlineContent = { Text("Tema") },
                    supportingContent = { Text("Siempre oscuro, con la paleta propia de SoundReel.") },
                    colors = sectionItemColors(),
                )
            }

            TonalSection(title = "Sistema y diagnóstico") {
                val tempMb = state.temporaryStorageBytes / (1024.0 * 1024.0)
                ListItem(
                    headlineContent = { Text("Archivos temporales") },
                    supportingContent = {
                        Text("${"%.1f".format(tempMb)} MB de descargas parciales o abandonadas.")
                    },
                    trailingContent = {
                        TextButton(onClick = onClearTemporaryStorage) {
                            Text("Limpiar")
                        }
                    },
                    colors = sectionItemColors(),
                )
                val openLinksComponent = remember(context) {
                    ComponentName(context, "com.musiclea.app.OpenLinksAlias")
                }
                var openLinksEnabled by remember {
                    mutableStateOf(
                        context.packageManager.getComponentEnabledSetting(openLinksComponent) !=
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Abrir enlaces con SoundReel",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Muestra SoundReel en «Abrir con» para enlaces de YouTube, TikTok, Instagram, Facebook y Pinterest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = openLinksEnabled,
                        onCheckedChange = { enabled ->
                            openLinksEnabled = enabled
                            val newState = if (enabled) {
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            } else {
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            }
                            context.packageManager.setComponentEnabledSetting(
                                openLinksComponent,
                                newState,
                                PackageManager.DONT_KILL_APP,
                            )
                        },
                    )
                }
                ListItem(
                    headlineContent = { Text("Batería en segundo plano") },
                    supportingContent = {
                        Text("Pon la app en «Sin restricciones» para evitar que el sistema corte playlists largas.")
                    },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        },
                                    )
                                }
                            },
                        ) {
                            Text("Abrir")
                        }
                    },
                    colors = sectionItemColors(),
                )
                var copiedReport by remember { mutableStateOf(false) }
                ListItem(
                    headlineContent = { Text("Informe de diagnóstico") },
                    supportingContent = {
                        Text(
                            if (copiedReport) {
                                "Copiado al portapapeles."
                            } else {
                                "Copia versión, arquitectura, motor y últimos errores para reportar fallos."
                            },
                        )
                    },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                val report = buildString {
                                    appendLine("SoundReel ${appVersion(context)}")
                                    appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                                    appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}")
                                    appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
                                    appendLine("Motor yt-dlp: ${state.engineVersion ?: "integrado"}")
                                    appendLine("Temporales: ${"%.1f".format(tempMb)} MB")
                                    if (state.recentFailures.isNotEmpty()) {
                                        appendLine("Últimos errores:")
                                        state.recentFailures.forEach { appendLine("- $it") }
                                    } else {
                                        appendLine("Últimos errores: ninguno")
                                    }
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("SoundReel diagnóstico", report))
                                copiedReport = true
                            },
                        ) {
                            Text("Copiar")
                        }
                    },
                    colors = sectionItemColors(),
                )
            }

            TonalSection(title = "Motor de descargas") {
                ListItem(
                    headlineContent = { Text("Versión del motor") },
                    supportingContent = {
                        Text(state.engineVersion ?: "Versión integrada, aún sin actualizar")
                    },
                    colors = sectionItemColors(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isUpdating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    TextButton(onClick = onUpdateEngine, enabled = !state.isUpdating) {
                        Text(if (state.isUpdating) "Actualizando" else "Actualizar motor")
                    }
                }
                Text(
                    text = "Las plataformas que lee esta app cambian a menudo. Actualizar el motor mantiene las descargas funcionando.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                state.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Distribución") {
                ListItem(
                    headlineContent = { Text("Canal") },
                    supportingContent = { Text("GitHub Releases") },
                    colors = sectionItemColors(),
                )
            }

            TonalSection(title = "Actualizaciones de la app") {
                ListItem(
                    headlineContent = { Text("Buscar actualizaciones") },
                    supportingContent = {
                        Text(
                            if (updateState.enabled) {
                                updateIntervalDescription(updateState.interval)
                            } else {
                                "Desactivado. La comprobación lee un repositorio público de GitHub, " +
                                    "así que permanece desactivada hasta que haya versiones publicadas " +
                                    "donde la app pueda leerlas."
                            }
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = updateState.enabled,
                            onCheckedChange = onEnabledChange,
                        )
                    },
                    colors = sectionItemColors(),
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    UpdateCheckInterval.entries.forEachIndexed { index, interval ->
                        SegmentedButton(
                            selected = interval == updateState.interval,
                            onClick = { onIntervalChange(interval) },
                            enabled = updateState.enabled,
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = UpdateCheckInterval.entries.size,
                            ),
                            label = { Text(updateIntervalLabel(interval)) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (updateState.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    TextButton(
                        onClick = onCheckNow,
                        enabled = updateState.enabled && !updateState.checking,
                    ) {
                        Text(if (updateState.checking) "Comprobando" else "Buscar ahora")
                    }
                }
                Text(
                    text = "La comprobación lee un repositorio público de GitHub. El aviso solo " +
                        "ofrece el APK cuando la versión publica un SHA-256 que esta app puede verificar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                updateState.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            TonalSection(title = "Licencias") {
                LICENSE_ENTRIES.forEach { entry ->
                    ListItem(
                        headlineContent = { Text(entry.name) },
                        supportingContent = { Text(entry.license) },
                        colors = sectionItemColors(),
                        modifier = Modifier.clickableRow { openLicense = entry },
                    )
                }
            }
        }
    }

    openLicense?.let { entry ->
        LicenseDialog(
            title = "${entry.name} · ${entry.license}",
            resourceId = entry.resourceId,
            onDismiss = { openLicense = null },
        )
    }

    webLoginTarget?.let { target ->
        val config = WebLoginProviders.configFor(target)
        if (config != null) {
            WebLoginDialog(
                config = config,
                onCookiesCaptured = { netscapeJar ->
                    onImportCookies(target, netscapeJar)
                    webLoginTarget = null
                },
                onDismiss = { webLoginTarget = null },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderDestinationRow(
    title: String,
    currentPath: String,
    presets: List<String>,
    onSelect: (String) -> Unit,
    onPickFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Actual: $currentPath",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { preset ->
                GlassChoice(
                    label = preset,
                    selected = currentPath.equals(preset, ignoreCase = true),
                    onClick = { onSelect(preset) },
                )
            }
            OutlinedButton(onClick = onPickFolder) {
                Text("Elegir carpeta…")
            }
        }
    }
}

/**
 * A license the app has to show.
 *
 * @property name the component the license belongs to.
 * @property license the name of the license.
 * @property resourceId the full text of the license, shipped with the app.
 */
private data class LicenseEntry(
    val name: String,
    val license: String,
    @param:RawRes val resourceId: Int,
)

@Composable
private fun LicenseDialog(
    title: String,
    @RawRes resourceId: Int,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val text by produceState(initialValue = "", resourceId) {
        value = withContext(Dispatchers.IO) {
            resources.openRawResource(resourceId).bufferedReader().use { it.readText() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

private fun appVersion(context: android.content.Context): String {
    @Suppress("DEPRECATION")
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}

private fun methodLabelInSpanish(method: String): String = when (method) {
    "NONE" -> "Ninguno"
    "COOKIES" -> "Cookies"
    "OAUTH" -> "OAuth"
    else -> method
}

private fun updateIntervalLabel(interval: UpdateCheckInterval): String = when (interval) {
    UpdateCheckInterval.DAILY -> "Diario"
    UpdateCheckInterval.WEEKLY -> "Semanal"
    UpdateCheckInterval.MANUAL -> "Manual"
}

/** What the chosen interval means, in one line, under the row title. */
private fun updateIntervalDescription(interval: UpdateCheckInterval): String = when (interval) {
    UpdateCheckInterval.DAILY -> "Busca nuevas versiones al abrir la app, una vez al día."
    UpdateCheckInterval.WEEKLY -> "Busca nuevas versiones al abrir la app, una vez por semana."
    UpdateCheckInterval.MANUAL -> "Solo busca cuando tú se lo pides."
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = clickable(onClick = onClick)

/**
 * A row that lets the section's own tone show through.
 *
 * `ListItem` fills with an opaque `surface` by default, which would punch a darker rectangle
 * through the tonal section and leave a bright hairline in every gap between the rows.
 */
@Composable
private fun sectionItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent)

private val LICENSE_ENTRIES = listOf(
    LicenseEntry("SoundReel", "GNU General Public License v3.0", R.raw.gpl_3_0),
    LicenseEntry("yt-dlp", "Unlicense", R.raw.unlicense),
    LicenseEntry(
        "youtubedl-android",
        "GNU General Public License v3.0",
        R.raw.gpl_3_0,
    ),
)

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    MusicLeaTheme {
        SettingsScreen(
            state = SettingsUiState(engineVersion = "2026.11.17"),
            onUpdateEngine = {},
            onImportCookies = { _, _ -> },
            onValidateCookies = {},
            onClearCookies = {},
            onBack = {},
        )
    }
}
