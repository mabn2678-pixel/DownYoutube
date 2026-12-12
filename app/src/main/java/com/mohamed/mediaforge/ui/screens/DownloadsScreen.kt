package com.mohamed.mediaforge.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.ConsoleLogEntry
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.EngineHealth
import com.mohamed.mediaforge.ui.locale.labelResId
import com.mohamed.mediaforge.ui.locale.titleResId
import com.mohamed.mediaforge.ui.player.MediaForgeVideoPlayerDialog
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
    forgeViewModel: ForgeViewModel,
    onOpenLocalLibrary: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allTasks by forgeViewModel.allTasks.collectAsStateWithLifecycle()
    val consoleLogs by forgeViewModel.consoleLogs.collectAsStateWithLifecycle()
    val engineHealth by forgeViewModel.engineHealth.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showConsoleSheet by remember { mutableStateOf(false) }
    var consoleFilterTaskId by remember { mutableStateOf<Long?>(null) }
    var consoleFilterTaskTitle by remember { mutableStateOf<String?>(null) }
    var playingTask by remember { mutableStateOf<DownloadTask?>(null) }

    val activeTasks = remember(allTasks) {
        allTasks.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.ANALYZING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PROCESSING_FFMPEG ||
                it.status == DownloadStatus.PAUSED
        }
    }
    val completedTasks = remember(allTasks) {
        allTasks.filter { it.status == DownloadStatus.COMPLETED }
    }
    val failedTasks = remember(allTasks) {
        allTasks.filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
    }
    val hasPausedTasks = remember(activeTasks) { activeTasks.any { it.status == DownloadStatus.PAUSED } }
    val hasRunningTasks = remember(activeTasks) { activeTasks.any { it.status != DownloadStatus.PAUSED } }

    val logsCopiedMsg = stringResource(R.string.console_logs_copied)
    val folderOpenedMsg = stringResource(R.string.downloads_folder_path_copied)

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenLocalLibrary,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("downloads_open_library_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.local_library_short_label))
                    }
                    FilledTonalButton(
                        onClick = {
                            consoleFilterTaskId = null
                            consoleFilterTaskTitle = null
                            showConsoleSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("downloads_open_console_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.downloads_open_console))
                    }
                }
            }

            // Bulk Controls Toolbar: Pause All / Resume All / Clear Completed
            if (activeTasks.isNotEmpty() || completedTasks.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasRunningTasks) {
                        OutlinedButton(
                            onClick = { forgeViewModel.pauseAllDownloads() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("downloads_pause_all_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.downloads_pause_all))
                        }
                    }
                    if (hasPausedTasks) {
                        FilledTonalButton(
                            onClick = { forgeViewModel.resumeAllDownloads() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("downloads_resume_all_button")
                        ) {
                            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.downloads_resume_all))
                        }
                    }
                    if (completedTasks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { forgeViewModel.clearCompletedTasks() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("downloads_clear_completed_button")
                        ) {
                            Icon(imageVector = Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.downloads_clear_completed))
                        }
                    }
                }
            }

            // 3 Tabs: Active / Completed / Failed
            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${stringResource(R.string.downloads_tab_active)} (${activeTasks.size})") },
                    modifier = Modifier.testTag("downloads_tab_active")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${stringResource(R.string.downloads_tab_completed)} (${completedTasks.size})") },
                    modifier = Modifier.testTag("downloads_tab_completed")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("${stringResource(R.string.downloads_tab_failed)} (${failedTasks.size})") },
                    modifier = Modifier.testTag("downloads_tab_failed")
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                label = "downloads_tab_transition",
                modifier = Modifier.weight(1f)
            ) { tab ->
                val list = when (tab) {
                    0 -> activeTasks
                    1 -> completedTasks
                    else -> failedTasks
                }
                val emptyTextRes = when (tab) {
                    0 -> R.string.downloads_empty_active
                    1 -> R.string.downloads_empty_completed
                    else -> R.string.downloads_empty_failed
                }

                if (list.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(emptyTextRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(list, key = { it.id }) { task ->
                            DownloadTaskCard(
                                task = task,
                                onCancel = { forgeViewModel.cancelTask(task.id) },
                                onRetry = { forgeViewModel.retryTask(task.id) },
                                onPlay = { playingTask = task },
                                onOpenFolder = {
                                    openContainingFolder(context, task.outputPath) { fallbackPath ->
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Folder Path", fallbackPath))
                                        scope.launch { snackbarHostState.showSnackbar("$folderOpenedMsg: $fallbackPath") }
                                    }
                                },
                                onOpenTaskLogs = {
                                    consoleFilterTaskId = task.id
                                    consoleFilterTaskTitle = task.title
                                    showConsoleSheet = true
                                },
                                onShare = {
                                    shareDownloadedTask(context, task)
                                },
                                onDelete = { forgeViewModel.deleteTask(task.id) }
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }

    // Live yt-dlp & FFmpeg Console ModalBottomSheet (global or per-task)
    if (showConsoleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showConsoleSheet = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            LiveConsoleSheetContent(
                logs = consoleLogs,
                engineHealth = engineHealth,
                initialTaskId = consoleFilterTaskId,
                taskTitle = consoleFilterTaskTitle,
                onCopy = { entries ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = entries.joinToString("\n") { "[${it.timestamp}] [${it.source}] ${it.message}" }
                    cm.setPrimaryClip(ClipData.newPlainText("MediaForge Logs", text))
                    scope.launch { snackbarHostState.showSnackbar(logsCopiedMsg) }
                },
                onClear = { forgeViewModel.clearConsoleLogs() }
            )
        }
    }

    // Enhanced Media3 ExoPlayer Dialog with auto-.srt, audio tracks & chapters
    playingTask?.let { task ->
        val filePath = task.outputPath
        if (!filePath.isNullOrBlank() && File(filePath).exists()) {
            MediaForgeVideoPlayerDialog(
                title = task.title,
                filePath = filePath,
                explicitSrtPath = task.srtOutputPath,
                onDismiss = { playingTask = null }
            )
        } else {
            playingTask = null
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenTaskLogs: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val isActive = task.status == DownloadStatus.QUEUED ||
        task.status == DownloadStatus.ANALYZING ||
        task.status == DownloadStatus.DOWNLOADING ||
        task.status == DownloadStatus.PROCESSING_FFMPEG
    val isPaused = task.status == DownloadStatus.PAUSED
    val isCompleted = task.status == DownloadStatus.COMPLETED
    val isFailedOrCanceled = task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELED
    val hasLocalFile = !task.outputPath.isNullOrBlank() && File(task.outputPath).exists()
    val hasSrt = !task.srtOutputPath.isNullOrBlank() || task.subtitlePreset.isEnabled

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_task_card_${task.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 86.dp, height = 54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!task.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = task.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Text(
                            text = task.platform.shortTag,
                            style = MonoDataStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(task.preset.titleResId()),
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (hasSrt) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.downloads_srt_badge),
                                    style = MonoDataStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = task.sizeLabel,
                            style = MonoDataStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isActive || isPaused) {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(task.status.labelResId())} • ${(task.progress * 100).toInt()}% • ${task.speedLabel} • ${stringResource(R.string.forge_eta_label, task.etaLabel)}",
                        style = MonoDataStyle,
                        color = if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        IconButton(
                            onClick = onOpenTaskLogs,
                            modifier = Modifier.testTag("download_logs_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Terminal,
                                contentDescription = stringResource(R.string.downloads_open_console)
                            )
                        }
                        if (isPaused) {
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("download_resume_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.downloads_resume_all),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("download_cancel_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.cd_cancel_download),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            } else {
                if (isFailedOrCanceled && !task.errorMessage.isNullOrBlank()) {
                    Text(
                        text = task.errorMessage,
                        style = MonoDataStyle,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(task.status.labelResId())} • ${task.saveFolder.folderName}",
                        style = MonoDataStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row {
                        IconButton(
                            onClick = onOpenTaskLogs,
                            modifier = Modifier.testTag("download_logs_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Terminal,
                                contentDescription = stringResource(R.string.downloads_open_console)
                            )
                        }
                        if (isCompleted && hasLocalFile) {
                            IconButton(
                                onClick = onPlay,
                                modifier = Modifier.testTag("download_play_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_media),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onOpenFolder,
                                modifier = Modifier.testTag("download_folder_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = stringResource(R.string.cd_open_folder)
                                )
                            }
                        }
                        if (isCompleted) {
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.testTag("download_share_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.cd_share_media)
                                )
                            }
                        }
                        if (isFailedOrCanceled) {
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("download_retry_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_retry_download),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("download_delete_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.cd_delete_item)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveConsoleSheetContent(
    logs: List<ConsoleLogEntry>,
    engineHealth: EngineHealth,
    initialTaskId: Long?,
    taskTitle: String?,
    onCopy: (List<ConsoleLogEntry>) -> Unit,
    onClear: () -> Unit
) {
    var filterByTask by remember(initialTaskId) { mutableStateOf(initialTaskId != null) }
    val displayedLogs = remember(logs, filterByTask, initialTaskId) {
        if (filterByTask && initialTaskId != null) {
            val matching = logs.filter { it.taskId == initialTaskId }
            matching.ifEmpty { logs }
        } else {
            logs
        }
    }
    val listState = rememberLazyListState()

    // Auto-scroll smoothly to the latest live yt-dlp / FFmpeg output line
    LaunchedEffect(displayedLogs.size) {
        if (displayedLogs.isNotEmpty()) {
            listState.animateScrollToItem(displayedLogs.lastIndex)
        }
    }

    val warningColor = Color(0xFFFFB300)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.console_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = taskTitle?.takeIf { filterByTask } ?: stringResource(R.string.console_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(
                    onClick = { onCopy(displayedLogs) },
                    modifier = Modifier.testTag("console_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_logs)
                    )
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("console_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_logs)
                    )
                }
            }
        }

        // Engine Binary Status Badges + optional Task Filter Chip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EngineBadge("yt-dlp", engineHealth.ytDlpReady)
            EngineBadge("FFmpeg", engineHealth.ffmpegReady)
            EngineBadge("aria2c", engineHealth.aria2cReady)
            if (initialTaskId != null) {
                FilterChip(
                    selected = filterByTask,
                    onClick = { filterByTask = !filterByTask },
                    shape = RoundedCornerShape(10.dp),
                    label = { Text("#$initialTaskId", style = MonoDataStyle) }
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            if (displayedLogs.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = stringResource(R.string.console_empty),
                        style = MonoDataStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(displayedLogs, key = { it.id }) { entry ->
                        val lineColor = when {
                            entry.isError -> MaterialTheme.colorScheme.error
                            entry.isWarning -> warningColor
                            entry.source.equals("FFmpeg", ignoreCase = true) -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = "[${entry.timestamp}] [${entry.source}] ${entry.message}",
                            style = MonoDataStyle,
                            color = lineColor
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun EngineBadge(name: String, ready: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (ready) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = "$name: ${stringResource(if (ready) R.string.console_state_ready else R.string.console_state_standby)}",
            style = MonoDataStyle,
            color = if (ready) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun shareDownloadedTask(context: Context, task: DownloadTask) {
    val file = task.outputPath?.let { File(it) }?.takeIf { it.exists() }
    if (file != null) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = when (file.extension.lowercase()) {
                "mp3", "m4a", "flac", "opus" -> "audio/*"
                else -> "video/*"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, task.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, task.title))
            return
        }
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, task.title)
        putExtra(Intent.EXTRA_TEXT, "${task.title}\n${task.outputPath ?: task.url}")
    }
    context.startActivity(Intent.createChooser(sendIntent, task.title))
}

private fun openContainingFolder(
    context: Context,
    filePath: String?,
    onFallbackCopy: (String) -> Unit
) {
    val folder = filePath?.let { File(it).parentFile }?.takeIf { it.exists() } ?: return
    val launched = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", folder)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "resource/folder")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    if (!launched) {
        onFallbackCopy(folder.absolutePath)
    }
}
