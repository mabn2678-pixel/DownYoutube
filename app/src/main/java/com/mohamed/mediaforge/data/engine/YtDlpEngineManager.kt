package com.mohamed.mediaforge.data.engine

import android.content.Context
import android.os.Environment
import com.mohamed.mediaforge.domain.model.ConsoleLogEntry
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.EngineHealth
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.domain.model.EngineUpdateState
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YtDlpEngineManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val commandBuilder: YtDlpCommandBuilder
) {
    private val initMutex = Mutex()
    private val logCounter = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _initState = MutableStateFlow<EngineInitState>(EngineInitState.Idle)
    val initState: StateFlow<EngineInitState> = _initState.asStateFlow()

    private val _updateState = MutableStateFlow<EngineUpdateState>(EngineUpdateState.Idle)
    val updateState: StateFlow<EngineUpdateState> = _updateState.asStateFlow()

    private val _health = MutableStateFlow(EngineHealth())
    val health: StateFlow<EngineHealth> = _health.asStateFlow()

    private val _logs = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val logs: StateFlow<List<ConsoleLogEntry>> = _logs.asStateFlow()

    fun appendLog(
        source: String,
        message: String,
        isError: Boolean = false,
        isWarning: Boolean = false,
        taskId: Long? = null
    ) {
        val trimmed = message.trim()
        val inferredWarn = isWarning || (!isError && trimmed.contains("WARNING", ignoreCase = true))
        val inferredErr = isError || trimmed.startsWith("ERROR:", ignoreCase = true)
        val entry = ConsoleLogEntry(
            id = logCounter.getAndIncrement(),
            timestamp = timeFormat.format(Date()),
            source = source,
            message = trimmed,
            isError = inferredErr,
            isWarning = inferredWarn,
            taskId = taskId
        )
        _logs.update { current -> (current + entry).takeLast(500) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    suspend fun initialize(): EngineInitState = withContext(Dispatchers.IO) {
        initMutex.withLock {
            val current = _initState.value
            if (current is EngineInitState.Ready) return@withLock current

            _initState.value = EngineInitState.Initializing
            appendLog("ENGINE", "Initializing YoutubeDL, FFmpeg, and Aria2c on Dispatchers.IO...")

            var ytReady = false
            var ffReady = false
            var ariaReady = false
            var version = "unavailable"
            var lastError: String? = null

            runCatching {
                YoutubeDL.getInstance().init(context)
                ytReady = true
                version = YoutubeDL.getInstance().version(context) ?: "embedded"
                appendLog("yt-dlp", "Initialized cleanly • version=$version")
            }.onFailure { err ->
                lastError = err.localizedMessage ?: "yt-dlp init error"
                appendLog("yt-dlp", "Init failed: $lastError", isError = true)
            }

            runCatching {
                FFmpeg.getInstance().init(context)
                ffReady = true
                appendLog("FFmpeg", "FFmpeg & FFprobe native binaries ready")
            }.onFailure { err ->
                appendLog("FFmpeg", "Init failed: ${err.localizedMessage}", isError = true)
            }

            runCatching {
                Aria2c.getInstance().init(context)
                ariaReady = true
                appendLog("aria2c", "Aria2c multi-stream binary ready")
            }.onFailure { err ->
                appendLog("aria2c", "Init failed: ${err.localizedMessage}", isError = true)
            }

            _health.value = EngineHealth(
                isInitialized = true,
                ytDlpReady = ytReady,
                ffmpegReady = ffReady,
                aria2cReady = ariaReady,
                ytDlpVersion = version,
                lastError = lastError
            )

            val finalState = if (ytReady) {
                EngineInitState.Ready(
                    ytDlpVersion = version,
                    ffmpegReady = ffReady,
                    aria2cReady = ariaReady
                )
            } else {
                EngineInitState.Error(
                    message = lastError ?: "Failed to initialize yt-dlp",
                    ytDlpReady = false,
                    ffmpegReady = ffReady,
                    aria2cReady = ariaReady
                )
            }
            _initState.value = finalState
            finalState
        }
    }

    suspend fun updateYtDlpNightly(): EngineUpdateState = withContext(Dispatchers.IO) {
        initialize()
        if (!_health.value.ytDlpReady) {
            val failed = EngineUpdateState.Failed(_health.value.lastError ?: "yt-dlp not ready")
            _updateState.value = failed
            return@withContext failed
        }

        _updateState.value = EngineUpdateState.Updating
        appendLog("yt-dlp", "Checking UpdateChannel.NIGHTLY for core update...")

        val resultState = runCatching {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel.NIGHTLY
            )
            val updatedVersion = YoutubeDL.getInstance().version(context) ?: _health.value.ytDlpVersion
            _health.update { it.copy(ytDlpVersion = updatedVersion) }
            if (_initState.value is EngineInitState.Ready) {
                _initState.update { state ->
                    if (state is EngineInitState.Ready) state.copy(ytDlpVersion = updatedVersion) else state
                }
            }

            when (status) {
                YoutubeDL.UpdateStatus.DONE -> {
                    appendLog("yt-dlp", "Updated to NIGHTLY version $updatedVersion")
                    EngineUpdateState.Updated(updatedVersion)
                }
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> {
                    appendLog("yt-dlp", "Already up to date ($updatedVersion)")
                    EngineUpdateState.AlreadyUpToDate(updatedVersion)
                }
                else -> {
                    appendLog("yt-dlp", "Update finished ($updatedVersion)")
                    EngineUpdateState.AlreadyUpToDate(updatedVersion)
                }
            }
        }.getOrElse { err ->
            val msg = err.localizedMessage ?: "Failed to update yt-dlp"
            appendLog("yt-dlp", "Nightly update error: $msg", isError = true)
            EngineUpdateState.Failed(msg)
        }

        _updateState.value = resultState
        resultState
    }

    fun resolveOutputDirectory(folder: SaveFolderOption, customSubpath: String = "MediaForge_Custom"): File {
        return when (folder) {
            SaveFolderOption.DOWNLOADS -> {
                val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                File(base, "MediaForge").apply { mkdirs() }
            }
            SaveFolderOption.MOVIES -> {
                val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                File(base, "MediaForge").apply { mkdirs() }
            }
            SaveFolderOption.COURSES -> {
                val base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                File(base, "MediaForge/Courses").apply { mkdirs() }
            }
            SaveFolderOption.CUSTOM -> {
                val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val cleanSub = com.mohamed.mediaforge.util.TextAndUrlUtils.sanitizeFilename(
                    customSubpath.ifBlank { "MediaForge_Custom" },
                    48
                )
                File(base, cleanSub).apply { mkdirs() }
            }
        }
    }

    suspend fun dumpSingleJson(
        url: String,
        flatPlaylist: Boolean = false,
        cookiesFilePath: String = ""
    ): Result<String> =
        withContext(Dispatchers.IO) {
            initialize()
            if (!_health.value.ytDlpReady) {
                return@withContext Result.failure(
                    IllegalStateException(_health.value.lastError ?: "yt-dlp binary unavailable")
                )
            }
            val request = commandBuilder.buildProbeJsonRequest(
                url = url,
                flatPlaylist = flatPlaylist,
                cookiesFilePath = cookiesFilePath
            )
            appendLog("yt-dlp", "Probing JSON (flat=$flatPlaylist) -> $url")
            runCatching {
                val response = YoutubeDL.getInstance().execute(request, "probe_${System.currentTimeMillis()}")
                if (response.exitCode != 0 || response.out.isBlank()) {
                    error(response.err.ifBlank { "Empty yt-dlp probe output" })
                }
                response.out
            }.onFailure { err ->
                appendLog("yt-dlp", "Probe fallback triggered: ${err.localizedMessage}", isError = true)
            }
        }

    suspend fun getVideoInfoQuick(
        url: String,
        cookiesFilePath: String = ""
    ): Result<com.yausername.youtubedl_android.mapper.VideoInfo> = withContext(Dispatchers.IO) {
        initialize()
        if (!_health.value.ytDlpReady) {
            return@withContext Result.failure(
                IllegalStateException(_health.value.lastError ?: "yt-dlp binary unavailable")
            )
        }
        val request = com.yausername.youtubedl_android.YoutubeDLRequest(
            com.mohamed.mediaforge.util.TextAndUrlUtils.normalizeVkUrl(url)
        ).apply {
            addOption("--no-check-certificate")
            if (cookiesFilePath.isNotBlank()) {
                val file = File(cookiesFilePath)
                if (file.exists() && file.canRead()) {
                    addOption("--cookies", file.absolutePath)
                }
            }
        }
        runCatching {
            YoutubeDL.getInstance().getInfo(request)
        }
    }

    suspend fun executeDownload(
        processId: String,
        spec: DownloadRequestSpec,
        taskId: Long? = null,
        onProgress: (progress: Float, etaSeconds: Long, line: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        initialize()
        val currentHealth = _health.value
        if (!currentHealth.ytDlpReady) {
            return@withContext Result.failure(
                IllegalStateException(currentHealth.lastError ?: "yt-dlp binary unavailable")
            )
        }

        val outDir = resolveOutputDirectory(spec.saveFolder)
        val request: YoutubeDLRequest = commandBuilder.buildRequest(
            spec = spec,
            outputDir = outDir,
            ffmpegAvailable = currentHealth.ffmpegReady,
            aria2cAvailable = currentHealth.aria2cReady
        )

        val effectiveDir = if (!spec.customSubfolder.isNullOrBlank()) {
            File(outDir, com.mohamed.mediaforge.util.TextAndUrlUtils.sanitizeFilename(spec.customSubfolder, 60)).apply { mkdirs() }
        } else {
            outDir
        }

        appendLog(
            source = "yt-dlp",
            message = "Starting [$processId] '${spec.customFilename.ifBlank { spec.title }}' [${spec.preset.title}] -> ${spec.saveFolder.folderName}",
            taskId = taskId
        )

        runCatching {
            val response = YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val cleanLine = line.orEmpty().trim()
                if (cleanLine.isNotEmpty()) {
                    val src = when {
                        cleanLine.contains("ffmpeg", ignoreCase = true) ||
                            cleanLine.contains("Merger", ignoreCase = true) ||
                            cleanLine.contains("ExtractAudio", ignoreCase = true) ||
                            cleanLine.contains("SubtitlesConvertor", ignoreCase = true) -> "FFmpeg"
                        cleanLine.contains("aria2", ignoreCase = true) -> "aria2c"
                        else -> "yt-dlp"
                    }
                    val isWarn = cleanLine.contains("WARNING", ignoreCase = true) || cleanLine.contains("WARN:", ignoreCase = true)
                    val isErr = cleanLine.contains("ERROR:", ignoreCase = true)
                    appendLog(src, cleanLine, isError = isErr, isWarning = isWarn, taskId = taskId)
                }
                onProgress((progress / 100f).coerceIn(0f, 1f), etaInSeconds, cleanLine)
            }

            if (response.exitCode != 0) {
                val errOut = response.err.ifBlank { "Exit code ${response.exitCode}" }
                appendLog("yt-dlp", "Failed: $errOut", isError = true, taskId = taskId)
                error(errOut)
            }

            val latestFile = effectiveDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".srt", true) && !it.name.endsWith(".lrc", true) && !it.name.startsWith(".") }
                ?.maxByOrNull { it.lastModified() }
                ?: effectiveDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.maxByOrNull { it.lastModified() }
                ?: effectiveDir

            appendLog("FFmpeg", "Saved artifact: ${latestFile.name}", taskId = taskId)
            latestFile
        }.onFailure { err ->
            appendLog("ENGINE", "Download aborted: ${err.localizedMessage}", isError = true, taskId = taskId)
        }
    }

    fun cancelProcess(processId: String) {
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
            appendLog("ENGINE", "Terminated process $processId")
        }
    }
}
