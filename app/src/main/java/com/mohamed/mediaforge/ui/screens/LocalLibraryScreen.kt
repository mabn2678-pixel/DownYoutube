package com.mohamed.mediaforge.ui.screens

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.ui.player.MediaForgeVideoPlayerDialog
import com.mohamed.mediaforge.ui.player.findMatchingSrtFiles
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class LocalMediaFilter {
    ALL, VIDEO, AUDIO, WITH_SRT
}

private data class LocalMediaItem(
    val file: File,
    val isAudio: Boolean,
    val srtFiles: List<File>,
    val sizeLabel: String,
    val folderLabel: String
)

/**
 * Local downloaded media explorer with integrated Media3 ExoPlayer that auto-loads sibling `.srt`
 * files, lets users customize subtitle size/color, switch multi-language audio tracks, and jump
 * between video chapters.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LocalLibraryScreen(
    forgeViewModel: ForgeViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allTasks by forgeViewModel.allTasks.collectAsStateWithLifecycle()

    var itemsList by remember { mutableStateOf<List<LocalMediaItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LocalMediaFilter.ALL) }
    var playingItem by remember { mutableStateOf<LocalMediaItem?>(null) }

    fun scanLibrary() {
        scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                val mediaExtensions = setOf("mp4", "mkv", "webm", "mov", "mp3", "m4a", "flac", "opus")
                val audioExtensions = setOf("mp3", "m4a", "flac", "opus")
                val roots = listOfNotNull(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                    context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                )
                val discoveredFiles = linkedMapOf<String, File>()
                roots.forEach { root ->
                    root.walkTopDown()
                        .filter { it.isFile && it.extension.lowercase(Locale.US) in mediaExtensions }
                        .forEach { discoveredFiles[it.absolutePath] = it }
                }
                allTasks.mapNotNull { it.outputPath }.forEach { path ->
                    val f = File(path)
                    if (f.exists() && f.isFile && f.extension.lowercase(Locale.US) in mediaExtensions) {
                        discoveredFiles[f.absolutePath] = f
                    }
                }
                discoveredFiles.values
                    .sortedByDescending { it.lastModified() }
                    .map { file ->
                        val srts = findMatchingSrtFiles(file)
                        val mb = file.length() / (1024.0 * 1024.0)
                        LocalMediaItem(
                            file = file,
                            isAudio = file.extension.lowercase(Locale.US) in audioExtensions,
                            srtFiles = srts,
                            sizeLabel = String.format(Locale.US, "%.1f MB", mb),
                            folderLabel = file.parentFile?.name ?: "MediaForge"
                        )
                    }
            }
            itemsList = scanned
        }
    }

    LaunchedEffect(allTasks.size) { scanLibrary() }

    val filteredItems by remember(itemsList, searchQuery, activeFilter) {
        derivedStateOf {
            itemsList.filter { item ->
                val matchesQuery = searchQuery.isBlank() ||
                    item.file.name.contains(searchQuery.trim(), ignoreCase = true)
                val matchesType = when (activeFilter) {
                    LocalMediaFilter.ALL -> true
                    LocalMediaFilter.VIDEO -> !item.isAudio
                    LocalMediaFilter.AUDIO -> item.isAudio
                    LocalMediaFilter.WITH_SRT -> item.srtFiles.isNotEmpty()
                }
                matchesQuery && matchesType
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.local_library_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("local_library_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { scanLibrary() },
                        modifier = Modifier.testTag("local_library_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.studio_srt_refresh)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.local_library_search_hint)) },
                    leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_library_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        LocalMediaFilter.ALL to R.string.local_library_filter_all,
                        LocalMediaFilter.VIDEO to R.string.local_library_filter_video,
                        LocalMediaFilter.AUDIO to R.string.local_library_filter_audio,
                        LocalMediaFilter.WITH_SRT to R.string.local_library_filter_srt
                    ).forEach { (filter, labelRes) ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                if (filteredItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.local_library_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredItems, key = { it.file.absolutePath }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { playingItem = item }
                                    .testTag("local_media_card_${item.file.name}"),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (item.isAudio) Icons.Filled.Audiotrack else Icons.Filled.Movie,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = item.file.nameWithoutExtension,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${item.file.extension.uppercase(Locale.US)} • ${item.sizeLabel} • ${item.folderLabel}",
                                                style = MonoDataStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (item.srtFiles.isNotEmpty()) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Subtitles,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = "SRT (${item.srtFiles.size})",
                                                            style = MonoDataStyle,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    IconButton(onClick = { playingItem = item }) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_play_media),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { item.file.delete() }
                                                scanLibrary()
                                            }
                                        }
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
        }
    }

    playingItem?.let { item ->
        MediaForgeVideoPlayerDialog(
            title = item.file.nameWithoutExtension,
            filePath = item.file.absolutePath,
            explicitSrtPath = item.srtFiles.firstOrNull()?.absolutePath,
            onDismiss = { playingItem = null }
        )
    }
}
