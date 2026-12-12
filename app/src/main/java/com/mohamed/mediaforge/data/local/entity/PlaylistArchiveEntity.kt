package com.mohamed.mediaforge.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tracks previously downloaded YouTube video IDs so re-downloading a playlist
 * skips already archived videos automatically.
 */
@Entity(tableName = "playlist_archive")
data class PlaylistArchiveEntity(
    @PrimaryKey val videoId: String,
    val playlistUrl: String = "",
    val title: String = "",
    val outputPath: String? = null,
    val downloadedAt: Long = System.currentTimeMillis()
)
