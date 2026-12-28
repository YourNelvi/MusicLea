package com.musiclea.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.musiclea.app.domain.repository.DownloadRepository
import org.koin.core.context.GlobalContext

/**
 * Receives the buttons of the download notification.
 *
 * The notification is shown while the app may not be on screen, so its actions arrive as
 * broadcasts and are handed to the same repository the screens use.
 */
class DownloadActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CANCEL_ALL) return
        runCatching { GlobalContext.get().get<DownloadRepository>() }
            .getOrNull()
            ?.cancelAll()
    }

    companion object {
        const val ACTION_CANCEL_ALL = "com.musiclea.app.action.CANCEL_ALL_DOWNLOADS"
    }
}
