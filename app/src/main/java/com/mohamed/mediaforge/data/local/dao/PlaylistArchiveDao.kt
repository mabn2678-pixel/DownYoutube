package com.mohamed.mediaforge.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mohamed.mediaforge.data.local.entity.PlaylistArchiveEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistArchiveDao {

    @Query("SELECT videoId FROM playlist_archive")
    fun observeArchivedVideoIds(): Flow<List<String>>

    @Query("SELECT videoId FROM playlist_archive")
    suspend fun getAllArchivedVideoIds(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_archive WHERE videoId = :videoId)")
    suspend fun isArchived(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PlaylistArchiveEntity)

    @Query("DELETE FROM playlist_archive")
    suspend fun clearAll()
}
