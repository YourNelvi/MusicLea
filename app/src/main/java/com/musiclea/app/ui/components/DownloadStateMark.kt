package com.musiclea.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musiclea.app.domain.model.DownloadState

/**
 * The mark that tells a download's state apart at a glance, without reading the words.
 *
 * A running download is its own progress ring, so the row carries the progress twice: as a ring
 * at the end and as a bar under the title.
 *
 * @param label what a reader that cannot see the mark hears instead of it.
 */
@Composable
fun DownloadStateMark(
    state: DownloadState,
    label: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    size: Dp = 24.dp,
) {
    when (state) {
        DownloadState.RUNNING -> CircularProgressIndicator(
            progress = { progress ?: 0f },
            modifier = modifier
                .size(size)
                .semantics { contentDescription = label },
            strokeWidth = 2.dp,
        )

        DownloadState.COMPLETED -> Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier.size(size),
        )

        DownloadState.FAILED -> Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier.size(size),
        )

        DownloadState.QUEUED -> Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.size(size),
        )
    }
}
