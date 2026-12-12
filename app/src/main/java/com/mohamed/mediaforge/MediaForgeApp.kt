package com.mohamed.mediaforge

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mohamed.mediaforge.core.adblock.FilterListManager
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MediaForgeApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var engineManager: YtDlpEngineManager

    @Inject
    lateinit var filterListManager: FilterListManager

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        appScope.launch {
            filterListManager.initializeFastFromDisk()
            filterListManager.schedulePeriodicUpdates()
        }
        appScope.launch {
            engineManager.initialize()
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val downloadChannel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                getString(R.string.notification_channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_downloads_desc)
            }
            val mediaChannel = NotificationChannel(
                MEDIA_PLAYBACK_CHANNEL_ID,
                getString(R.string.notification_channel_media_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_media_desc)
            }
            manager.createNotificationChannel(downloadChannel)
            manager.createNotificationChannel(mediaChannel)
        }
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "mediaforge_downloads"
        const val MEDIA_PLAYBACK_CHANNEL_ID = "mediaforge_browser_media"
    }
}
