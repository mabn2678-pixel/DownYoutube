package com.mohamed.mediaforge.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mohamed.mediaforge.data.local.entity.SavedFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedFolderDao {

    @Query("SELECT * FROM saved_folders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: SavedFolderEntity): Long

    @Query("DELETE FROM saved_folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}
