package com.mohamed.mediaforge.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mohamed.mediaforge.domain.model.AiQuickOption
import com.mohamed.mediaforge.domain.model.AudioTrackPreset
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import com.mohamed.mediaforge.ui.theme.SaveFolderOption

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val title: String,
    val customFilename: String,
    val author: String,
    val thumbnailUrl: String?,
    val platform: String,
    val preset: String,
    val status: String,
    val progress: Float,
    val bitrateLabel: String,
    val sizeLabel: String,
    val speedLabel: String,
    val etaLabel: String,
    val outputPath: String?,
    val srtOutputPath: String?,
    val saveFolder: String,
    val customSubfolder: String?,
    val audioPreset: String,
    val subtitlePreset: String,
    val includeAutoSubs: Boolean,
    val aiQuickOption: String,
    val useAria2c: Boolean,
    val isSocialImpersonate: Boolean,
    val embedMetadata: Boolean,
    val allowAv01: Boolean,
    val skipDownloadedArchive: Boolean,
    val clipStart: String?,
    val clipEnd: String?,
    val containerFormat: String,
    val errorMessage: String?,
    val createdAt: Long
)

fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
    id = id,
    url = url,
    title = title,
    customFilename = customFilename,
    author = author,
    thumbnailUrl = thumbnailUrl,
    platform = runCatching { MediaPlatform.valueOf(platform) }.getOrDefault(MediaPlatform.OTHER),
    preset = runCatching { MediaFormatPreset.valueOf(preset) }.getOrDefault(MediaFormatPreset.VIDEO_1080P_MP4),
    status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
    progress = progress,
    bitrateLabel = bitrateLabel,
    sizeLabel = sizeLabel,
    speedLabel = speedLabel,
    etaLabel = etaLabel,
    outputPath = outputPath,
    srtOutputPath = srtOutputPath,
    saveFolder = runCatching { SaveFolderOption.valueOf(saveFolder) }.getOrDefault(SaveFolderOption.DOWNLOADS),
    customSubfolder = customSubfolder,
    audioPreset = runCatching { AudioTrackPreset.valueOf(audioPreset) }.getOrDefault(AudioTrackPreset.ORIGINAL),
    subtitlePreset = runCatching { SubtitlePreset.valueOf(subtitlePreset) }.getOrDefault(SubtitlePreset.NONE),
    includeAutoSubs = includeAutoSubs,
    aiQuickOption = runCatching { AiQuickOption.valueOf(aiQuickOption) }.getOrDefault(AiQuickOption.SKIP),
    useAria2c = useAria2c,
    isSocialImpersonate = isSocialImpersonate,
    embedMetadata = embedMetadata,
    allowAv01 = allowAv01,
    skipDownloadedArchive = skipDownloadedArchive,
    clipStart = clipStart,
    clipEnd = clipEnd,
    containerFormat = containerFormat,
    errorMessage = errorMessage,
    createdAt = createdAt
)

fun DownloadTask.toEntity(): DownloadTaskEntity = DownloadTaskEntity(
    id = id,
    url = url,
    title = title,
    customFilename = customFilename,
    author = author,
    thumbnailUrl = thumbnailUrl,
    platform = platform.name,
    preset = preset.name,
    status = status.name,
    progress = progress,
    bitrateLabel = bitrateLabel,
    sizeLabel = sizeLabel,
    speedLabel = speedLabel,
    etaLabel = etaLabel,
    outputPath = outputPath,
    srtOutputPath = srtOutputPath,
    saveFolder = saveFolder.name,
    customSubfolder = customSubfolder,
    audioPreset = audioPreset.name,
    subtitlePreset = subtitlePreset.name,
    includeAutoSubs = includeAutoSubs,
    aiQuickOption = aiQuickOption.name,
    useAria2c = useAria2c,
    isSocialImpersonate = isSocialImpersonate,
    embedMetadata = embedMetadata,
    allowAv01 = allowAv01,
    skipDownloadedArchive = skipDownloadedArchive,
    clipStart = clipStart,
    clipEnd = clipEnd,
    containerFormat = containerFormat,
    errorMessage = errorMessage,
    createdAt = createdAt
)
