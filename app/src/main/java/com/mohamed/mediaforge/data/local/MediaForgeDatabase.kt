package com.mohamed.mediaforge.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.mohamed.mediaforge.data.local.dao.DownloadTaskDao
import com.mohamed.mediaforge.data.local.dao.PlaylistArchiveDao
import com.mohamed.mediaforge.data.local.dao.SavedFolderDao
import com.mohamed.mediaforge.data.local.entity.DownloadTaskEntity
import com.mohamed.mediaforge.data.local.entity.PlaylistArchiveEntity
import com.mohamed.mediaforge.data.local.entity.SavedFolderEntity

@Database(
    entities = [
        DownloadTaskEntity::class,
        PlaylistArchiveEntity::class,
        SavedFolderEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class MediaForgeDatabase : RoomDatabase() {
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun playlistArchiveDao(): PlaylistArchiveDao
    abstract fun savedFolderDao(): SavedFolderDao
}
