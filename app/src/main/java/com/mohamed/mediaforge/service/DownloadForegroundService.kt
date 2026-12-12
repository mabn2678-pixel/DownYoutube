package com.mohamed.mediaforge.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mohamed.mediaforge.MainActivity
import com.mohamed.mediaforge.MediaForgeApp
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.data.download.DownloadManager
import com.mohamed.mediaforge.data.download.DownloadQueueManager
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.local.dao.DownloadTaskDao
import com.mohamed.mediaforge.data.local.dao.PlaylistArchiveDao
import com.mohamed.mediaforge.data.local.entity.PlaylistArchiveEntity
import com.mohamed.mediaforge.data.local.entity.toDomain
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.ui.locale.LocaleManager
import com.mohamed.mediaforge.ui.theme.AppLanguage
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import com.mohamed.mediaforge.util.FilenameSanitizer
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class DownloadForegroundService : Service() {

    @Inject lateinit var dao: DownloadTaskDao
    @Inject lateinit var playlistArchiveDao: PlaylistArchiveDao
    @Inject lateinit var engineManager: YtDlpEngineManager
    @Inject lateinit var downloadManager: DownloadManager
    @Inject lateinit var queueManager: DownloadQueueManager
    @Inject lateinit var themePreferences: ThemePreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dispatcherJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                serviceScope.launch {
                    queueManager.pauseAll()
                    stopForegroundAndSelf()
                }
            }
            ACTION_STOP_CURRENT -> {
                serviceScope.launch {
                    queueManager.pauseAll()
                    stopForegroundAndSelf()
                }
            }
            ACTION_CANCEL_ALL -> {
                serviceScope.launch {
                    downloadManager.cancelAllActive()
                    queueManager.notifyWidgetCountChanged()
                    stopForegroundAndSelf()
                }
            }
            else -> {
                promoteToForeground(
                    title = getString(R.string.app_name),
                    subtitle = getString(R.string.notification_download_initializing),
                    progress = 0,
                    indeterminate = true
                )
                ensureDispatcherRunning()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureDispatcherRunning() {
        if (dispatcherJob?.isActive == true) return
        dispatcherJob = serviceScope.launch {
            while (isActive) {
                val claimed = queueManager.claimNextAvailableTasks()
                if (claimed.isNotEmpty()) {
                    queueManager.notifyWidgetCountChanged()
                    claimed.forEach { entity ->
                        launch {
                            try {
                                processTask(entity.id)
                            } finally {
                                queueManager.releaseTaskSlot(entity.id)
                                queueManager.notifyWidgetCountChanged()
                            }
                        }
                    }
                }
                delay(350)
                if (!queueManager.hasActiveOrQueuedWork()) {
                    break
                }
            }
            queueManager.notifyWidgetCountChanged()
            stopForegroundAndSelf()
        }
    }

    private suspend fun processTask(taskId: Long) {
        val entity = dao.getTaskById(taskId) ?: return
        val task = entity.toDomain()

        val settings = runCatching { themePreferences.themeSettingsFlow.first() }.getOrNull()
        val language = settings?.language ?: AppLanguage.ARABIC
        val localizedCtx = LocaleManager.createLocalizedContext(applicationContext, language)
        val notificationManager = getSystemService(NotificationManager::class.java)

        val displayName = task.customFilename.ifBlank { task.title }
        val processId = "mf_task_$taskId"

        updateOngoingNotification(
            localizedCtx = localizedCtx,
            title = displayName,
            contentText = localizedCtx.getString(R.string.notification_download_initializing),
            progress = 0,
            indeterminate = true
        )

        dao.updateProgress(
            taskId = taskId,
            status = DownloadStatus.DOWNLOADING.name,
            progress = 0.02f,
            speedLabel = "--",
            etaLabel = "--:--",
            sizeLabel = task.sizeLabel
        )

        val spec = DownloadRequestSpec(
            url = task.url,
            title = task.title,
            customFilename = displayName,
            author = task.author,
            thumbnailUrl = task.thumbnailUrl,
            platform = task.platform,
            preset = task.preset,
            saveFolder = task.saveFolder,
            customSubfolder = task.customSubfolder,
            audioPreset = task.audioPreset,
            subtitlePreset = task.subtitlePreset,
            includeAutoSubs = task.includeAutoSubs,
            aiQuickOption = task.aiQuickOption,
            useAria2c = task.useAria2c,
            isSocialImpersonate = task.isSocialImpersonate,
            embedChapters = task.embedMetadata,
            allowAv01 = task.allowAv01 || (settings?.allowAv01 ?: false),
            cookiesFilePath = settings?.cookiesFilePath.orEmpty(),
            skipDownloadedArchive = task.skipDownloadedArchive,
            clipStart = task.clipStart,
            clipEnd = task.clipEnd,
            containerFormat = task.containerFormat
        )

        var lastNotifiedPct = -1

        val result = engineManager.executeDownload(
            processId = processId,
            spec = spec,
            taskId = taskId
        ) { progress, etaSeconds, line ->
            val isMuxing = line.contains("ffmpeg", ignoreCase = true) ||
                line.contains("Merger", ignoreCase = true) ||
                line.contains("ExtractAudio", ignoreCase = true) ||
                line.contains("SubtitlesConvertor", ignoreCase = true)
            val status = if (isMuxing) DownloadStatus.PROCESSING_FFMPEG else DownloadStatus.DOWNLOADING
            val speed = extractSpeed(line) ?: "--"
            val size = extractSize(line) ?: task.sizeLabel
            val eta = formatEta(etaSeconds)
            val pct = (progress * 100).toInt().coerceIn(0, 100)

            serviceScope.launch {
                val cur = dao.getTaskById(taskId)?.status
                if (cur != DownloadStatus.PAUSED.name && cur != DownloadStatus.CANCELED.name) {
                    dao.updateProgress(
                        taskId = taskId,
                        status = status.name,
                        progress = progress,
                        speedLabel = speed,
                        etaLabel = eta,
                        sizeLabel = size
                    )
                }
            }

            if (pct != lastNotifiedPct && (pct % 3 == 0 || isMuxing)) {
                lastNotifiedPct = pct
                val runningCount = queueManager.runningCount.value
                val titleText = if (runningCount > 1) "$displayName (+${runningCount - 1})" else displayName
                val text = if (isMuxing) {
                    localizedCtx.getString(R.string.notification_download_muxing)
                } else {
                    localizedCtx.getString(R.string.notification_download_progress, pct, speed, eta)
                }
                updateOngoingNotification(
                    localizedCtx = localizedCtx,
                    title = titleText,
                    contentText = text,
                    progress = pct,
                    indeterminate = isMuxing
                )
            }
        }

        val currentStatus = dao.getTaskById(taskId)?.status
        if (currentStatus == DownloadStatus.CANCELED.name || currentStatus == DownloadStatus.PAUSED.name) {
            return
        }

        result.fold(
            onSuccess = { outputFile ->
                val finalSize = formatBytes(outputFile.length())
                val matchingSrt = outputFile.parentFile?.listFiles()
                    ?.firstOrNull { f ->
                        f.isFile &&
                            (f.extension.equals("srt", true) || f.extension.equals("lrc", true)) &&
                            f.name.startsWith(displayName, ignoreCase = true)
                    }

                dao.updateCompletion(
                    taskId = taskId,
                    status = DownloadStatus.COMPLETED.name,
                    progress = 1f,
                    outputPath = outputFile.absolutePath,
                    srtOutputPath = matchingSrt?.absolutePath,
                    sizeLabel = finalSize,
                    errorMessage = null
                )

                FilenameSanitizer.extractYouTubeVideoId(task.url)?.let { ytId ->
                    playlistArchiveDao.upsert(
                        PlaylistArchiveEntity(
                            videoId = ytId,
                            playlistUrl = task.url,
                            title = task.title,
                            outputPath = outputFile.absolutePath
                        )
                    )
                }

                // Immediately index video & optional subtitle in Android MediaStore / Gallery
                scanMediaFile(outputFile, taskId)
                matchingSrt?.let { scanMediaFile(it, taskId) }

                notificationManager?.notify(
                    COMPLETION_NOTIFICATION_BASE + taskId.toInt(),
                    buildCompletionNotification(
                        localizedCtx = localizedCtx,
                        title = localizedCtx.getString(R.string.notification_download_complete_title),
                        body = localizedCtx.getString(
                            R.string.notification_download_complete_body,
                            outputFile.name,
                            finalSize
                        )
                    )
                )
            },
            onFailure = { err ->
                val errText = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: localizedCtx.getString(R.string.error_download_failed)
                dao.updateCompletion(
                    taskId = taskId,
                    status = DownloadStatus.FAILED.name,
                    progress = 0f,
                    outputPath = null,
                    srtOutputPath = null,
                    sizeLabel = task.sizeLabel,
                    errorMessage = errText
                )
                notificationManager?.notify(
                    COMPLETION_NOTIFICATION_BASE + taskId.toInt(),
                    buildCompletionNotification(
                        localizedCtx = localizedCtx,
                        title = localizedCtx.getString(R.string.notification_download_failed_title),
                        body = errText
                    )
                )
            }
        )
    }

    private fun scanMediaFile(file: File, taskId: Long? = null) {
        if (!file.exists()) return
        runCatching {
            MediaScannerConnection.scanFile(
                applicationContext,
                arrayOf(file.absolutePath),
                null
            ) { path, _ ->
                engineManager.appendLog("GALLERY", "MediaScanner indexed: $path", taskId = taskId)
            }
        }
    }

    private fun promoteToForeground(
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean
    ) {
        val notification = buildOngoingNotification(applicationContext, title, subtitle, progress, indeterminate)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, FOREGROUND_NOTIFICATION_ID, notification, serviceType)
        }
    }

    private fun updateOngoingNotification(
        localizedCtx: Context,
        title: String,
        contentText: String,
        progress: Int,
        indeterminate: Boolean
    ) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(
            FOREGROUND_NOTIFICATION_ID,
            buildOngoingNotification(localizedCtx, title, contentText, progress, indeterminate)
        )
    }

    private fun buildOngoingNotification(
        ctx: Context,
        title: String,
        contentText: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pausePendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_PAUSE_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelAllPendingIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_CANCEL_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(ctx, MediaForgeApp.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .addAction(0, ctx.getString(R.string.notification_action_stop), pausePendingIntent)
            .addAction(0, ctx.getString(R.string.notification_action_cancel_all), cancelAllPendingIntent)
            .build()
    }

    private fun buildCompletionNotification(
        localizedCtx: Context,
        title: String,
        body: String
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(localizedCtx, MediaForgeApp.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun extractSpeed(line: String): String? =
        Regex("""(\d+(?:\.\d+)?\s*[KMG]i?B/s)""").find(line)?.groupValues?.getOrNull(1)

    private fun extractSize(line: String): String? =
        Regex("""of\s+~?(\d+(?:\.\d+)?\s*[KMG]i?B)""").find(line)?.groupValues?.getOrNull(1)

    private fun formatEta(seconds: Long): String {
        if (seconds < 0) return "--:--"
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "-- MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    companion object {
        const val ACTION_START_QUEUE = "com.mohamed.mediaforge.action.START_QUEUE"
        const val ACTION_PAUSE_ALL = "com.mohamed.mediaforge.action.PAUSE_ALL"
        const val ACTION_STOP_CURRENT = "com.mohamed.mediaforge.action.STOP_CURRENT"
        const val ACTION_CANCEL_ALL = "com.mohamed.mediaforge.action.CANCEL_ALL"
        private const val FOREGROUND_NOTIFICATION_ID = 4001
        private const val COMPLETION_NOTIFICATION_BASE = 5000
    }
}
