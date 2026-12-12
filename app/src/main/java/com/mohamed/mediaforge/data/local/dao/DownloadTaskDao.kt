package com.mohamed.mediaforge.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mohamed.mediaforge.data.local.entity.DownloadTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getQueuedTasks(limit: Int): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT 1")
    suspend fun getNextQueuedTask(): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'ANALYZING', 'DOWNLOADING', 'PROCESSING_FFMPEG')")
    suspend fun getActiveTasks(): List<DownloadTaskEntity>

    @Query("SELECT COUNT(*) FROM download_tasks WHERE status IN ('QUEUED', 'ANALYZING', 'DOWNLOADING', 'PROCESSING_FFMPEG')")
    suspend fun getActiveTaskCount(): Int

    @Query("SELECT * FROM download_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): DownloadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DownloadTaskEntity): Long

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            progress = :progress,
            speedLabel = :speedLabel,
            etaLabel = :etaLabel,
            sizeLabel = :sizeLabel
        WHERE id = :taskId
        """
    )
    suspend fun updateProgress(
        taskId: Long,
        status: String,
        progress: Float,
        speedLabel: String,
        etaLabel: String,
        sizeLabel: String
    )

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            progress = :progress,
            outputPath = :outputPath,
            srtOutputPath = :srtOutputPath,
            sizeLabel = :sizeLabel,
            errorMessage = :errorMessage
        WHERE id = :taskId
        """
    )
    suspend fun updateCompletion(
        taskId: Long,
        status: String,
        progress: Float,
        outputPath: String?,
        srtOutputPath: String? = null,
        sizeLabel: String,
        errorMessage: String?
    )

    @Query(
        """
        UPDATE download_tasks
        SET status = 'QUEUED',
            progress = 0,
            speedLabel = '--',
            etaLabel = '--:--',
            errorMessage = NULL
        WHERE id = :taskId
        """
    )
    suspend fun requeueTask(taskId: Long)

    @Query("UPDATE download_tasks SET status = 'PAUSED' WHERE status IN ('QUEUED', 'ANALYZING', 'DOWNLOADING', 'PROCESSING_FFMPEG')")
    suspend fun pauseAllActive()

    @Query("UPDATE download_tasks SET status = 'QUEUED' WHERE status = 'PAUSED'")
    suspend fun resumeAllPaused()

    @Query("DELETE FROM download_tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: Long)

    @Query("DELETE FROM download_tasks WHERE status = 'COMPLETED'")
    suspend fun clearCompletedOnly()

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELED')")
    suspend fun clearFinished()
}
