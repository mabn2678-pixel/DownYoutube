package com.mohamed.mediaforge.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.local.dao.DownloadTaskDao
import com.mohamed.mediaforge.data.local.entity.DownloadTaskEntity
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.service.DownloadForegroundService
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates sequential or concurrent (1–3) download slots, pause/resume bulk actions,
 * and active-count synchronization for notifications and the Home Screen Glance widget.
 */
@Singleton
class DownloadQueueManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DownloadTaskDao,
    private val engineManager: YtDlpEngineManager,
    private val themePreferences: ThemePreferences
) {
    private val dispatchMutex = Mutex()
    private val runningTaskIds = linkedSetOf<Long>()

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    private val _runningCount = MutableStateFlow(0)
    val runningCount: StateFlow<Int> = _runningCount.asStateFlow()

    suspend fun maxConcurrentLimit(): Int =
        runCatching { themePreferences.themeSettingsFlow.first().maxConcurrentDownloads.coerceIn(1, 3) }
            .getOrDefault(2)

    suspend fun claimNextAvailableTasks(): List<DownloadTaskEntity> = dispatchMutex.withLock {
        if (_isQueuePaused.value) return@withLock emptyList()
        val limit = maxConcurrentLimit()
        val availableSlots = (limit - runningTaskIds.size).coerceAtLeast(0)
        if (availableSlots == 0) return@withLock emptyList()

        val candidates = dao.getQueuedTasks(availableSlots + runningTaskIds.size)
            .filter { it.id !in runningTaskIds }
            .take(availableSlots)

        candidates.forEach { task ->
            runningTaskIds.add(task.id)
            dao.updateProgress(
                taskId = task.id,
                status = DownloadStatus.ANALYZING.name,
                progress = 0.01f,
                speedLabel = "--",
                etaLabel = "--:--",
                sizeLabel = task.sizeLabel
            )
        }
        _runningCount.value = runningTaskIds.size
        candidates
    }

    suspend fun releaseTaskSlot(taskId: Long) = dispatchMutex.withLock {
        runningTaskIds.remove(taskId)
        _runningCount.value = runningTaskIds.size
    }

    suspend fun hasActiveOrQueuedWork(): Boolean = dispatchMutex.withLock {
        runningTaskIds.isNotEmpty() || (!_isQueuePaused.value && dao.getNextQueuedTask() != null)
    }

    suspend fun getActiveTaskCount(): Int = runCatching { dao.getActiveTaskCount() }.getOrDefault(0)

    suspend fun pauseAll() {
        _isQueuePaused.value = true
        val active = dao.getActiveTasks()
        active.forEach { task ->
            engineManager.cancelProcess("mf_task_${task.id}")
        }
        dispatchMutex.withLock {
            runningTaskIds.clear()
            _runningCount.value = 0
        }
        dao.pauseAllActive()
        engineManager.appendLog("QUEUE", "Paused ${active.size} active/queued downloads")
        notifyWidgetCountChanged()
    }

    suspend fun resumeAll() {
        _isQueuePaused.value = false
        dao.resumeAllPaused()
        engineManager.appendLog("QUEUE", "Resumed paused downloads")
        startServiceIfNeeded()
        notifyWidgetCountChanged()
    }

    suspend fun clearCompleted() {
        dao.clearCompletedOnly()
        engineManager.appendLog("QUEUE", "Cleared completed download records")
        notifyWidgetCountChanged()
    }

    fun startServiceIfNeeded() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START_QUEUE
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    suspend fun notifyWidgetCountChanged() {
        val active = getActiveTaskCount()
        runCatching {
            com.mohamed.mediaforge.widget.MediaForgeGlanceWidget.updateActiveCount(context, active)
        }
    }
}
