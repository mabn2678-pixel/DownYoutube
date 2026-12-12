package com.mohamed.mediaforge.data.repository

import com.mohamed.mediaforge.data.download.DownloadManager
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.domain.model.ConsoleLogEntry
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.EngineHealth
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.domain.model.EngineUpdateState
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.VideoProbeResult
import com.mohamed.mediaforge.domain.repository.DownloadRepository
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val downloadManager: DownloadManager,
    private val videoProbeRepository: VideoProbeRepository,
    private val engineManager: YtDlpEngineManager,
    private val themePreferences: ThemePreferences
) : DownloadRepository {

    override val allTasks: Flow<List<DownloadTask>> = downloadManager.allTasks

    override val engineInitState: StateFlow<EngineInitState> = engineManager.initState

    override val engineUpdateState: StateFlow<EngineUpdateState> = engineManager.updateState

    override val engineHealth: StateFlow<EngineHealth> = engineManager.health

    override val consoleLogs: StateFlow<List<ConsoleLogEntry>> = engineManager.logs

    override suspend fun probeUrl(rawInput: String): Result<VideoProbeResult> {
        val prefs = runCatching { themePreferences.themeSettingsFlow.first() }.getOrNull()
        return videoProbeRepository.probeVideo(
            rawInput = rawInput,
            allowAv01 = prefs?.allowAv01 ?: false,
            cookiesFilePath = prefs?.cookiesFilePath.orEmpty()
        )
    }

    override suspend fun probePlaylist(rawInput: String): Result<PlaylistProbeResult> {
        val prefs = runCatching { themePreferences.themeSettingsFlow.first() }.getOrNull()
        return videoProbeRepository.probePlaylist(
            rawInput = rawInput,
            cookiesFilePath = prefs?.cookiesFilePath.orEmpty()
        )
    }

    override suspend fun enqueueDownload(spec: DownloadRequestSpec): Long =
        downloadManager.enqueue(spec)

    override suspend fun enqueuePlaylistBatch(specs: List<DownloadRequestSpec>): List<Long> =
        downloadManager.enqueueBatch(specs)

    override suspend fun retryDownload(taskId: Long) =
        downloadManager.retry(taskId)

    override suspend fun updateYtDlpNightly(): EngineUpdateState =
        engineManager.updateYtDlpNightly()

    override suspend fun cancelDownload(taskId: Long) =
        downloadManager.cancel(taskId)

    override suspend fun deleteTask(taskId: Long) =
        downloadManager.delete(taskId)

    override suspend fun clearCompleted() =
        downloadManager.clearFinished()

    override fun clearLogs() =
        engineManager.clearLogs()
}
