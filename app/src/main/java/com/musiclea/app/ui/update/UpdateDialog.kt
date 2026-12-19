package com.musiclea.app.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.musiclea.app.data.update.downloadProgressPercent
import com.musiclea.app.data.update.formatApkSize
import com.musiclea.app.domain.update.AvailableUpdate

/**
 * The update notice: name the version, show what changed, how big the APK is, and either download
 * it or open the release page.
 *
 * The download is only offered when the release publishes both an APK and a SHA-256. Without the
 * hash there is no way to prove the downloaded bytes are the published ones, so the notice stays
 * on the release page instead of offering an install it cannot verify.
 */
@Composable
fun UpdateDialog(
    update: AvailableUpdate,
    installedVersion: String,
    downloadState: UpdateDownloadState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenRelease: () -> Unit,
    onDismiss: () -> Unit,
) {
    val downloading = downloadState is UpdateDownloadState.Downloading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Actualización disponible",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "SoundReel ${update.versionName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Versión $installedVersion instalada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                update.apkSizeBytes?.let { bytes ->
                    val size = formatApkSize(bytes)
                    if (size.isNotEmpty()) {
                        Text(
                            text = "Tamaño del APK: $size",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (update.downloadable) {
                    Text(
                        text = "Se verificará el SHA-256 antes de instalar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Play Protect scans every APK that is not installed from the Play Store, and
                    // it warns on apps Google has never seen published there. Saying so here saves
                    // the fear of a malware warning that is only about the distribution channel.
                    Text(
                        text = "Si Android muestra un aviso de Play Protect, elige " +
                            "\"Instalar de todas formas\": SoundReel se publica fuera de Play Store.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                when (downloadState) {
                    is UpdateDownloadState.Downloading -> DownloadProgress(downloadState)

                    is UpdateDownloadState.Failed -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    UpdateDownloadState.Idle,
                    is UpdateDownloadState.Ready,
                    -> Unit
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = update.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        // A release can be longer than a small phone's dialog. A bounded,
                        // scrollable block keeps every line reachable without stretching the
                        // dialog past the screen.
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onOpenRelease) {
                    Text("Ver versión")
                }

                if (update.downloadable) {
                    TextButton(onClick = if (downloading) onCancelDownload else onDownload) {
                        Text(if (downloading) "Cancelar" else "Descargar")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Más tarde")
            }
        },
    )
}

@Composable
private fun DownloadProgress(state: UpdateDownloadState.Downloading) {
    val percent = downloadProgressPercent(state.bytesRead, state.totalBytes)

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = if (percent != null) "Descargando… $percent %" else "Descargando…",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(6.dp))

    if (percent != null) {
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        // Without a Content-Length there is no honest percentage; a bar that invents one would
        // look stuck at a number that never matches reality.
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Explains the one prerequisite Android will not let the app grant itself.
 *
 * "I enabled it" checks again instead of trusting the user: a settings screen can be left
 * without granting anything, and the install would fail silently after the download already
 * happened.
 */
@Composable
fun InstallPermissionDialog(
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Permiso necesario",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = "Android no permite que una app instale un paquete descargado fuera de " +
                    "la tienda sin tu permiso.\n\nActiva \"Instalar aplicaciones desconocidas\" para " +
                    "SoundReel e inténtalo de nuevo.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onOpenSettings) {
                    Text("Abrir ajustes")
                }
                TextButton(onClick = onRetry) {
                    Text("Ya lo activé")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Más tarde")
            }
        },
    )
}
