package com.musiclea.app.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.musiclea.app.MainActivity
import com.musiclea.app.R
import com.musiclea.app.domain.engine.ResultNotifications
import com.musiclea.app.domain.repository.DownloadServiceController
import com.musiclea.app.domain.settings.DownloadSettings
import kotlin.math.roundToInt

/**
 * Keeps active downloads alive when the user switches apps or turns off the screen.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val activeCount = intent?.getIntExtra(EXTRA_COUNT, 1) ?: 1
        val title = intent?.getStringExtra(EXTRA_TITLE)
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        val statusText = intent?.getStringExtra(EXTRA_STATUS)

        val notification = buildNotification(
            context = this,
            activeCount = activeCount,
            title = title,
            progressPercent = progress.takeIf { it in 0..100 },
            statusText = statusText,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    /**
     * Android 15 limits how long a data-sync service may run in one stretch. The system asks the
     * service to stop, and ignoring it makes the app crash; the downloads that were running are
     * left for the user to resume.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(
        context: Context,
        activeCount: Int,
        title: String?,
        progressPercent: Int?,
        statusText: String? = null,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val headline = title?.takeIf { it.isNotBlank() } ?: if (activeCount == 1) {
            "Descargando 1 archivo"
        } else {
            "Descargando $activeCount archivos"
        }
        val subtitle = when {
            !statusText.isNullOrBlank() && progressPercent != null -> "$statusText · $progressPercent%"
            !statusText.isNullOrBlank() -> statusText
            activeCount > 1 && progressPercent != null -> "$progressPercent% · $activeCount en curso"
            activeCount > 1 -> "$activeCount en curso"
            progressPercent != null -> "Descargando · $progressPercent%"
            else -> "Procesando descarga..."
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(headline)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancelar todo",
                cancelAllIntent(context),
            )
            .apply {
                if (progressPercent != null) {
                    setProgress(100, progressPercent, false)
                } else {
                    setProgress(0, 0, true)
                }
            }
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "musiclea_downloads"
        private const val RESULTS_CHANNEL_ID = "musiclea_download_results"
        private const val NOTIFICATION_ID = 1001
        internal const val SUMMARY_RESULT_ID = "download-results-summary"

        private fun cancelAllIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, DownloadActionReceiver::class.java).apply {
                action = DownloadActionReceiver.ACTION_CANCEL_ALL
                setPackage(context.packageName)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        private const val ACTION_UPDATE = "com.musiclea.app.action.UPDATE_DOWNLOAD"
        private const val ACTION_STOP = "com.musiclea.app.action.STOP_DOWNLOAD"
        private const val EXTRA_COUNT = "extra_count"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_STATUS = "extra_status"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Descargas en curso",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Progreso de las descargas activas en segundo plano"
                }
                manager.createNotificationChannel(channel)
            }
            if (manager.getNotificationChannel(RESULTS_CHANNEL_ID) == null) {
                val resultsChannel = NotificationChannel(
                    RESULTS_CHANNEL_ID,
                    "Estado de descargas",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Avisos cuando una descarga se completa o falla"
                }
                manager.createNotificationChannel(resultsChannel)
            }
        }

        fun update(
            context: Context,
            activeCount: Int,
            title: String?,
            progress: Float?,
            statusText: String? = null,
        ) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_COUNT, activeCount)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PROGRESS, progress?.let { (it.coerceIn(0f, 1f) * 100).roundToInt() } ?: -1)
                putExtra(EXTRA_STATUS, statusText)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun notifyResult(
            context: Context,
            id: String,
            headline: String,
            detail: String,
            onlyAlertOnce: Boolean = false,
        ) {
            ensureChannel(context)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val openIntent = PendingIntent.getActivity(
                context,
                id.hashCode(),
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, RESULTS_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(headline)
                .setContentText(detail)
                .setAutoCancel(true)
                .setOnlyAlertOnce(onlyAlertOnce)
                .setContentIntent(openIntent)
                .build()
            runCatching {
                manager.notify(id.hashCode(), notification)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}

class AndroidDownloadServiceController(
    private val context: Context,
    private val settings: DownloadSettings? = null,
) : DownloadServiceController {
    private val appContext = context.applicationContext

    /** What finished since the last time nothing was downloading. */
    private var tally = ResultTally()
    private var batchOpen = false

    override fun update(activeCount: Int, title: String?, progress: Float?) {
        updateState(activeCount, title, progress, null)
    }

    @Synchronized
    override fun updateState(
        activeCount: Int,
        title: String?,
        progress: Float?,
        statusText: String?,
    ) {
        if (activeCount <= 0) {
            stop()
            return
        }
        if (!batchOpen) {
            // A new stretch of downloads starts counting from zero.
            batchOpen = true
            tally = ResultTally()
        }
        DownloadForegroundService.update(appContext, activeCount, title, progress, statusText)
    }

    @Synchronized
    override fun notifyCompleted(id: String, title: String, qualityLabel: String?) {
        val detail = listOfNotNull(
            title.takeIf { it.isNotBlank() },
            qualityLabel?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        when (settings?.current()?.resultNotifications ?: ResultNotifications.SUMMARY) {
            ResultNotifications.NONE -> Unit
            ResultNotifications.EACH -> DownloadForegroundService.notifyResult(
                context = appContext,
                id = id,
                headline = "Descarga completada",
                detail = detail,
            )

            ResultNotifications.SUMMARY -> {
                tally = tally.withCompleted(detail)
                postSummary()
            }
        }
    }

    @Synchronized
    override fun notifyFailed(id: String, title: String, reason: String?) {
        val detail = listOfNotNull(
            title.takeIf { it.isNotBlank() },
            reason?.takeIf { it.isNotBlank() },
        ).joinToString(" — ")
        when (settings?.current()?.resultNotifications ?: ResultNotifications.SUMMARY) {
            ResultNotifications.NONE -> Unit
            ResultNotifications.EACH -> DownloadForegroundService.notifyResult(
                context = appContext,
                id = id,
                headline = "Error en la descarga",
                detail = detail,
            )

            ResultNotifications.SUMMARY -> {
                tally = tally.withFailed(detail)
                postSummary()
            }
        }
    }

    private fun postSummary() {
        DownloadForegroundService.notifyResult(
            context = appContext,
            id = DownloadForegroundService.SUMMARY_RESULT_ID,
            headline = tally.headline(),
            detail = tally.detail(),
            onlyAlertOnce = tally.total > 1,
        )
    }

    @Synchronized
    override fun stop() {
        batchOpen = false
        DownloadForegroundService.stop(appContext)
    }
}
