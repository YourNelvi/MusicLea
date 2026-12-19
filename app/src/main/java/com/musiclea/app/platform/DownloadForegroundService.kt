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
import com.musiclea.app.domain.repository.DownloadServiceController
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

        val notification = buildNotification(
            context = this,
            activeCount = activeCount,
            title = title,
            progressPercent = progress.takeIf { it in 0..100 },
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

    private fun buildNotification(
        context: Context,
        activeCount: Int,
        title: String?,
        progressPercent: Int?,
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
            activeCount > 1 && progressPercent != null -> "$progressPercent% · $activeCount en curso"
            activeCount > 1 -> "$activeCount en curso"
            progressPercent != null -> "$progressPercent%"
            else -> "Procesando descarga..."
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(headline)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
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
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_UPDATE = "com.musiclea.app.action.UPDATE_DOWNLOAD"
        private const val ACTION_STOP = "com.musiclea.app.action.STOP_DOWNLOAD"
        private const val EXTRA_COUNT = "extra_count"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Descargas",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Progreso de las descargas activas en segundo plano"
            }
            manager.createNotificationChannel(channel)
        }

        fun update(context: Context, activeCount: Int, title: String?, progress: Float?) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_COUNT, activeCount)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_PROGRESS, progress?.let { (it.coerceIn(0f, 1f) * 100).roundToInt() } ?: -1)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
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
) : DownloadServiceController {
    private val appContext = context.applicationContext

    override fun update(activeCount: Int, title: String?, progress: Float?) {
        if (activeCount <= 0) {
            stop()
            return
        }
        DownloadForegroundService.update(appContext, activeCount, title, progress)
    }

    override fun stop() {
        DownloadForegroundService.stop(appContext)
    }
}
