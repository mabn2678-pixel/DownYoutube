package com.mohamed.mediaforge.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.mohamed.mediaforge.data.engine.YtDlpCommandBuilder
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.local.dao.DownloadTaskDao
import com.mohamed.mediaforge.data.local.dao.PlaylistArchiveDao
import com.mohamed.mediaforge.data.local.entity.toDomain
import com.mohamed.mediaforge.data.local.entity.toEntity
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.usecase.DetectPlatformUseCase
import com.mohamed.mediaforge.service.DownloadForegroundService
import com.mohamed.mediaforge.util.FilenameSanitizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DownloadTaskDao,
    private val playlistArchiveDao: PlaylistArchiveDao,
    private val engineManager: YtDlpEngineManager,
    private val commandBuilder: YtDlpCommandBuilder,
    private val detectPlatformUseCase: DetectPlatformUseCase
) {
    val allTasks: Flow<List<DownloadTask>> =
        dao.observeAllTasks().map { entities -> entities.map { it.toDomain() } }

    suspend fun enqueue(spec: DownloadRequestSpec): Long {
        val normalizedUrl = detectPlatformUseCase.extractFirstUrl(spec.url) ?: spec.url.trim()
        val platform = detectPlatformUseCase.detectPlatform(normalizedUrl)
        val safeFilename = commandBuilder.sanitizeFilename(spec.customFilename.ifBlank { spec.title }, platform)

        val task = DownloadTask(
            url = normalizedUrl,
            title = spec.title.ifBlank { safeFilename },
            customFilename = safeFilename,
            author = spec.author.ifBlank { platform.displayName },
            thumbnailUrl = spec.thumbnailUrl,
            platform = platform,
            preset = spec.preset,
            status = DownloadStatus.QUEUED,
            progress = 0f,
            bitrateLabel = spec.preset.bitrateLabel,
            sizeLabel = "-- MB",
            speedLabel = "--",
            etaLabel = "--:--",
            saveFolder = spec.saveFolder,
            customSubfolder = spec.customSubfolder,
            audioPreset = spec.audioPreset,
            subtitlePreset = spec.subtitlePreset,
            includeAutoSubs = spec.includeAutoSubs,
            aiQuickOption = spec.aiQuickOption,
            useAria2c = spec.useAria2c,
            isSocialImpersonate = spec.isSocialImpersonate,
            embedMetadata = spec.embedChapters,
            allowAv01 = spec.allowAv01,
            skipDownloadedArchive = spec.skipDownloadedArchive,
            clipStart = spec.clipStart,
            clipEnd = spec.clipEnd,
            containerFormat = spec.containerFormat
        )

        val taskId = dao.insertTask(task.toEntity())
        engineManager.appendLog(
            "QUEUE",
            "Queued #$taskId '$safeFilename' [${spec.preset.title}] srt=${spec.subtitlePreset.name} audio=${spec.audioPreset.name}"
        )
        startForegroundDownloadService()
        return taskId
    }

    suspend fun enqueueBatch(specs: List<DownloadRequestSpec>): List<Long> {
        val archivedIds = playlistArchiveDao.getAllArchivedVideoIds().toSet()
        val ids = specs.mapNotNull { spec ->
            val normalizedUrl = detectPlatformUseCase.extractFirstUrl(spec.url) ?: spec.url.trim()
            if (spec.skipDownloadedArchive) {
                val ytId = FilenameSanitizer.extractYouTubeVideoId(normalizedUrl)
                if (ytId != null && ytId in archivedIds) {
                    engineManager.appendLog("ARCHIVE", "Skipped already downloaded video ($ytId): ${spec.title}")
                    return@mapNotNull null
                }
            }
            val platform = detectPlatformUseCase.detectPlatform(normalizedUrl)
            val safeFilename = commandBuilder.sanitizeFilename(spec.customFilename.ifBlank { spec.title }, platform)
            val task = DownloadTask(
                url = normalizedUrl,
                title = spec.title.ifBlank { safeFilename },
                customFilename = safeFilename,
                author = spec.author.ifBlank { platform.displayName },
                thumbnailUrl = spec.thumbnailUrl,
                platform = platform,
                preset = spec.preset,
                status = DownloadStatus.QUEUED,
                progress = 0f,
                bitrateLabel = spec.preset.bitrateLabel,
                sizeLabel = "-- MB",
                speedLabel = "--",
                etaLabel = "--:--",
                saveFolder = spec.saveFolder,
                customSubfolder = spec.customSubfolder,
                audioPreset = spec.audioPreset,
                subtitlePreset = spec.subtitlePreset,
                includeAutoSubs = spec.includeAutoSubs,
                aiQuickOption = spec.aiQuickOption,
                useAria2c = spec.useAria2c,
                isSocialImpersonate = spec.isSocialImpersonate,
                embedMetadata = spec.embedChapters,
                allowAv01 = spec.allowAv01,
                skipDownloadedArchive = spec.skipDownloadedArchive,
                clipStart = spec.clipStart,
                clipEnd = spec.clipEnd,
                containerFormat = spec.containerFormat
            )
            dao.insertTask(task.toEntity())
        }
        if (ids.isNotEmpty()) {
            engineManager.appendLog("QUEUE", "Queued playlist batch of ${ids.size} items")
            startForegroundDownloadService()
        }
        return ids
    }

    suspend fun retry(taskId: Long) {
        dao.requeueTask(taskId)
        engineManager.appendLog("QUEUE", "Retrying task #$taskId")
        startForegroundDownloadService()
    }

    suspend fun cancel(taskId: Long) {
        engineManager.cancelProcess("mf_task_$taskId")
        dao.updateCompletion(
            taskId = taskId,
            status = DownloadStatus.CANCELED.name,
            progress = 0f,
            outputPath = null,
            sizeLabel = "-- MB",
            errorMessage = null
        )
    }

    suspend fun cancelAllActive() {
        dao.getActiveTasks().forEach { active ->
            engineManager.cancelProcess("mf_task_${active.id}")
            dao.updateCompletion(
                taskId = active.id,
                status = DownloadStatus.CANCELED.name,
                progress = 0f,
                outputPath = null,
                sizeLabel = active.sizeLabel,
                errorMessage = null
            )
        }
    }

    suspend fun delete(taskId: Long) {
        engineManager.cancelProcess("mf_task_$taskId")
        dao.deleteById(taskId)
    }

    suspend fun clearFinished() {
        dao.clearFinished()
    }

    private fun startForegroundDownloadService() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START_QUEUE
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            engineManager.appendLog("SERVICE", "Foreground start error: ${err.localizedMessage}", isError = true)
        }
    }
}
