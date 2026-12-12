package com.mohamed.mediaforge.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mohamed.mediaforge.MainActivity
import com.mohamed.mediaforge.MediaForgeApp
import com.mohamed.mediaforge.R

/**
 * Foreground Media Playback service that keeps YouTube audio playing smoothly in the background
 * when the screen turns off or the user switches apps.
 */
class BrowserBackgroundMediaService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.browser_bg_playback_title)
                val notification = buildNotification(title)
                val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
                runCatching {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
                }
            }
        }
        return START_STICKY
    }

    private fun buildNotification(title: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            901,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            902,
            Intent(this, BrowserBackgroundMediaService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, MediaForgeApp.MEDIA_PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(getString(R.string.browser_bg_playback_active))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.mohamed.mediaforge.browser.BG_MEDIA_START"
        const val ACTION_STOP = "com.mohamed.mediaforge.browser.BG_MEDIA_STOP"
        const val EXTRA_TITLE = "extra_title"
        private const val NOTIFICATION_ID = 4901

        fun start(context: Context, title: String) {
            val intent = Intent(context, BrowserBackgroundMediaService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BrowserBackgroundMediaService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
