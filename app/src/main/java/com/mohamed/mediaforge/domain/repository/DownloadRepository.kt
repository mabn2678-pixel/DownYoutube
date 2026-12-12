package com.mohamed.mediaforge.domain.repository

import com.mohamed.mediaforge.domain.model.ConsoleLogEntry
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.EngineHealth
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.domain.model.EngineUpdateState
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.VideoProbeResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface DownloadRepository {
    val allTasks: Flow<List<DownloadTask>>
    val engineInitState: StateFlow<EngineInitState>
    val engineUpdateState: StateFlow<EngineUpdateState>
    val engineHealth: StateFlow<EngineHealth>
    val consoleLogs: StateFlow<List<ConsoleLogEntry>>

    suspend fun probeUrl(rawInput: String): Result<VideoProbeResult>

    suspend fun probePlaylist(rawInput: String): Result<PlaylistProbeResult>

    suspend fun enqueueDownload(spec: DownloadRequestSpec): Long

    suspend fun enqueuePlaylistBatch(specs: List<DownloadRequestSpec>): List<Long>

    suspend fun retryDownload(taskId: Long)

    suspend fun updateYtDlpNightly(): EngineUpdateState

    suspend fun cancelDownload(taskId: Long)

    suspend fun deleteTask(taskId: Long)

    suspend fun clearCompleted()

    fun clearLogs()
}
