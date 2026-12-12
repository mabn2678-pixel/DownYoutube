package com.mohamed.mediaforge.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohamed.mediaforge.data.download.DownloadManager
import com.mohamed.mediaforge.data.download.DownloadQueueManager
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.local.dao.SavedFolderDao
import com.mohamed.mediaforge.data.local.entity.SavedFolderEntity
import com.mohamed.mediaforge.data.repository.PlaylistProbeRepository
import com.mohamed.mediaforge.data.repository.VideoProbeRepository
import com.mohamed.mediaforge.domain.model.AiQuickOption
import com.mohamed.mediaforge.domain.model.AudioTrackPreset
import com.mohamed.mediaforge.domain.model.ConsoleLogEntry
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.EngineHealth
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.domain.model.EngineUpdateState
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.PlaylistVideoItem
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import com.mohamed.mediaforge.domain.model.VideoProbeResult
import com.mohamed.mediaforge.domain.router.SmartRouteTarget
import com.mohamed.mediaforge.domain.router.SmartUrlRouter
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import com.mohamed.mediaforge.util.TextAndUrlUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface VideoProbeUiState {
    data object Idle : VideoProbeUiState
    data class Loading(val url: String) : VideoProbeUiState
    data class Success(val result: VideoProbeResult) : VideoProbeUiState
    data class Error(val message: String, val url: String) : VideoProbeUiState
}

sealed interface PlaylistProbeUiState {
    data object Idle : PlaylistProbeUiState
    data class Loading(val url: String) : PlaylistProbeUiState
    data class Success(val result: PlaylistProbeResult) : PlaylistProbeUiState
    data class Error(val message: String, val url: String) : PlaylistProbeUiState
}

@HiltViewModel
class ForgeViewModel @Inject constructor(
    private val downloadManager: DownloadManager,
    private val queueManager: DownloadQueueManager,
    private val probeRepository: VideoProbeRepository,
    private val playlistProbeRepository: PlaylistProbeRepository,
    private val engineManager: YtDlpEngineManager,
    private val smartUrlRouter: SmartUrlRouter,
    private val themePreferences: ThemePreferences,
    private val savedFolderDao: SavedFolderDao
) : ViewModel() {

    val engineInitState: StateFlow<EngineInitState> = engineManager.initState
    val engineUpdateState: StateFlow<EngineUpdateState> = engineManager.updateState
    val engineHealth: StateFlow<EngineHealth> = engineManager.health
    val consoleLogs: StateFlow<List<ConsoleLogEntry>> = engineManager.logs
    val isQueuePaused: StateFlow<Boolean> = queueManager.isQueuePaused

    val savedFolders: StateFlow<List<SavedFolderEntity>> = savedFolderDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val allTasks: StateFlow<List<DownloadTask>> = downloadManager.allTasks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _videoProbeState = MutableStateFlow<VideoProbeUiState>(VideoProbeUiState.Idle)
    val videoProbeState: StateFlow<VideoProbeUiState> = _videoProbeState.asStateFlow()

    private val _playlistProbeState = MutableStateFlow<PlaylistProbeUiState>(PlaylistProbeUiState.Idle)
    val playlistProbeState: StateFlow<PlaylistProbeUiState> = _playlistProbeState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            engineManager.initialize()
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun routeUrl(rawInput: String): SmartRouteTarget? = smartUrlRouter.route(rawInput)

    fun probeVideo(rawUrl: String) {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            val settings = themePreferences.themeSettingsFlow.first()
            _videoProbeState.value = VideoProbeUiState.Loading(cleaned)
            probeRepository.probeVideo(
                rawInput = cleaned,
                allowAv01 = settings.allowAv01,
                cookiesFilePath = settings.cookiesFilePath
            ).onSuccess { probe ->
                _videoProbeState.value = VideoProbeUiState.Success(probe)
            }.onFailure { err ->
                _videoProbeState.value = VideoProbeUiState.Error(
                    message = err.localizedMessage ?: "Probe failed",
                    url = cleaned
                )
            }
        }
    }

    fun clearVideoProbe() {
        _videoProbeState.value = VideoProbeUiState.Idle
    }

    fun probePlaylist(rawUrl: String) {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            val settings = themePreferences.themeSettingsFlow.first()
            _playlistProbeState.value = PlaylistProbeUiState.Loading(cleaned)
            playlistProbeRepository.probePlaylistOrChannel(
                rawInput = cleaned,
                cookiesFilePath = settings.cookiesFilePath
            ).onSuccess { playlist ->
                _playlistProbeState.value = PlaylistProbeUiState.Success(playlist)
            }.onFailure { err ->
                _playlistProbeState.value = PlaylistProbeUiState.Error(
                    message = err.localizedMessage ?: "Playlist probe failed",
                    url = cleaned
                )
            }
        }
    }

    fun enqueueDownload(spec: DownloadRequestSpec) {
        viewModelScope.launch {
            val settings = themePreferences.themeSettingsFlow.first()
            val enriched = spec.copy(
                allowAv01 = settings.allowAv01,
                cookiesFilePath = spec.cookiesFilePath.ifBlank { settings.cookiesFilePath },
                customSubfolder = if (spec.saveFolder == SaveFolderOption.CUSTOM && spec.customSubfolder.isNullOrBlank()) {
                    settings.customFolderSubpath
                } else {
                    spec.customSubfolder
                }
            )
            downloadManager.enqueue(enriched)
            _statusBanner.value = enriched.customFilename.ifBlank { enriched.title }
        }
    }

    fun enqueueSocialQuickDownload(
        rawUrl: String,
        platform: MediaPlatform,
        preset: MediaFormatPreset = MediaFormatPreset.VIDEO_1080P_MP4,
        saveFolder: SaveFolderOption = SaveFolderOption.DOWNLOADS
    ) {
        viewModelScope.launch {
            val settings = themePreferences.themeSettingsFlow.first()
            val normalized = if (platform == MediaPlatform.VK) {
                TextAndUrlUtils.normalizeVkUrl(rawUrl)
            } else {
                rawUrl.trim()
            }
            val probe = probeRepository.probeVideo(
                rawInput = normalized,
                allowAv01 = settings.allowAv01,
                cookiesFilePath = settings.cookiesFilePath
            ).getOrNull()

            val title = probe?.title ?: "${platform.displayName} Media"
            val safeName = probe?.sanitizedFilename ?: TextAndUrlUtils.sanitizeFilename(title)
            val spec = DownloadRequestSpec(
                url = probe?.url ?: normalized,
                title = title,
                customFilename = safeName,
                author = probe?.channel ?: platform.displayName,
                thumbnailUrl = probe?.thumbnailUrl,
                platform = platform,
                preset = preset,
                saveFolder = saveFolder,
                audioPreset = AudioTrackPreset.ORIGINAL,
                subtitlePreset = SubtitlePreset.NONE,
                includeAutoSubs = false,
                aiQuickOption = AiQuickOption.SKIP,
                useAria2c = true,
                isSocialImpersonate = true,
                embedChapters = true,
                allowAv01 = settings.allowAv01,
                cookiesFilePath = settings.cookiesFilePath
            )
            downloadManager.enqueue(spec)
            _statusBanner.value = safeName
        }
    }

    fun enqueuePlaylistSelection(
        playlist: PlaylistProbeResult,
        selectedItems: List<PlaylistVideoItem>,
        preset: MediaFormatPreset,
        audioPreset: AudioTrackPreset,
        subtitlePreset: SubtitlePreset,
        includeAutoSubs: Boolean,
        saveFolder: SaveFolderOption,
        useSubfolder: Boolean,
        autoNumbering: Boolean,
        skipDownloaded: Boolean
    ) {
        if (selectedItems.isEmpty()) return
        viewModelScope.launch {
            val settings = themePreferences.themeSettingsFlow.first()
            val subfolder = if (useSubfolder) playlist.sanitizedFolderName else null
            val specs = selectedItems.map { item ->
                val prefix = if (autoNumbering) String.format("%02d - ", item.index) else ""
                val safeTitle = TextAndUrlUtils.sanitizeFilename("$prefix${item.title}", 90)
                DownloadRequestSpec(
                    url = item.url,
                    title = "$prefix${item.title}",
                    customFilename = safeTitle,
                    author = playlist.channel,
                    thumbnailUrl = item.thumbnailUrl,
                    platform = MediaPlatform.YOUTUBE,
                    preset = preset,
                    saveFolder = saveFolder,
                    customSubfolder = subfolder,
                    audioPreset = audioPreset,
                    subtitlePreset = subtitlePreset,
                    includeAutoSubs = includeAutoSubs,
                    aiQuickOption = AiQuickOption.SKIP,
                    useAria2c = false,
                    isSocialImpersonate = false,
                    embedChapters = true,
                    allowAv01 = settings.allowAv01,
                    cookiesFilePath = settings.cookiesFilePath,
                    skipDownloadedArchive = skipDownloaded
                )
            }
            downloadManager.enqueueBatch(specs)
            _statusBanner.value = "${playlist.playlistTitle} (${specs.size})"
        }
    }

    fun retryTask(taskId: Long) {
        viewModelScope.launch { downloadManager.retry(taskId) }
    }

    fun cancelTask(taskId: Long) {
        viewModelScope.launch { downloadManager.cancel(taskId) }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch { downloadManager.delete(taskId) }
    }

    fun clearFinishedTasks() {
        viewModelScope.launch { downloadManager.clearFinished() }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch { queueManager.clearCompleted() }
    }

    fun pauseAllDownloads() {
        viewModelScope.launch { queueManager.pauseAll() }
    }

    fun resumeAllDownloads() {
        viewModelScope.launch { queueManager.resumeAll() }
    }

    fun updateYtDlpNightly() {
        viewModelScope.launch { engineManager.updateYtDlpNightly() }
    }

    fun clearConsoleLogs() {
        engineManager.clearLogs()
    }

    fun addSavedFolder(label: String, treeUri: String, displayPath: String) {
        viewModelScope.launch {
            savedFolderDao.insert(
                SavedFolderEntity(
                    label = label.ifBlank { "Custom" },
                    treeUri = treeUri,
                    displayPath = displayPath
                )
            )
            themePreferences.setCustomFolderSubpath(label.ifBlank { "MediaForge_Custom" })
        }
    }
}
