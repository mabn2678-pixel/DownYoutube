package com.mohamed.mediaforge.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores favorite save folders including user-chosen Storage Access Framework (SAF) tree URIs.
 */
@Entity(tableName = "saved_folders")
data class SavedFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val treeUri: String,
    val displayPath: String,
    val createdAt: Long = System.currentTimeMillis()
)
