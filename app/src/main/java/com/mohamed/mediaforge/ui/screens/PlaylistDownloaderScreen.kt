package com.mohamed.mediaforge.ui.screens

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.AudioTrackPreset
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import com.mohamed.mediaforge.ui.locale.labelResId
import com.mohamed.mediaforge.ui.locale.titleResId
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.PlaylistProbeUiState
import com.mohamed.mediaforge.util.TextAndUrlUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaylistDownloaderScreen(
    playlistUrl: String,
    forgeViewModel: ForgeViewModel,
    themeSettings: ThemeSettings,
    onBack: () -> Unit,
    onDownloadsQueued: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val probeState by forgeViewModel.playlistProbeState.collectAsStateWithLifecycle()

    var urlInput by remember(playlistUrl) { mutableStateOf(playlistUrl) }
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var rangeInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var hideAlreadyDownloaded by remember { mutableStateOf(false) }

    var selectedPreset by remember { mutableStateOf(MediaFormatPreset.VIDEO_1080P_MP4) }
    var selectedAudio by remember { mutableStateOf(AudioTrackPreset.ORIGINAL) }
    var selectedSubtitle by remember { mutableStateOf(SubtitlePreset.ARABIC) }
    var includeAutoSubs by remember { mutableStateOf(true) }
    var useSubfolder by remember { mutableStateOf(true) }
    var autoNumbering by remember { mutableStateOf(true) }
    var skipDownloaded by remember { mutableStateOf(true) }

    LaunchedEffect(playlistUrl) {
        if (playlistUrl.isNotBlank()) {
            forgeViewModel.probePlaylist(playlistUrl)
        }
    }

    LaunchedEffect(probeState) {
        if (probeState is PlaylistProbeUiState.Success) {
            val items = (probeState as PlaylistProbeUiState.Success).result.items
            // Pre-select non-downloaded videos by default for smart workflow
            val fresh = items.filterNot { it.isAlreadyDownloaded }.map { it.index }.toSet()
            selectedIndices = fresh.ifEmpty { items.map { it.index }.toSet() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.playlist_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("playlist_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Playlist / Channel URL Paste Bar
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                label = { Text(stringResource(R.string.playlist_url_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            if (clipText.isNotBlank()) {
                                                urlInput = clipText.trim()
                                                forgeViewModel.probePlaylist(urlInput)
                                            }
                                        },
                                        modifier = Modifier.testTag("playlist_paste_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentPaste,
                                            contentDescription = stringResource(R.string.cd_paste_url)
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("playlist_url_input")
                            )
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (urlInput.isNotBlank()) {
                                        forgeViewModel.probePlaylist(urlInput)
                                    }
                                },
                                enabled = urlInput.isNotBlank() && probeState !is PlaylistProbeUiState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("playlist_probe_button")
                            ) {
                                Icon(imageVector = Icons.Filled.PlaylistPlay, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.playlist_fetch_button),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                when (val state = probeState) {
                    is PlaylistProbeUiState.Idle -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.playlist_idle_prompt),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is PlaylistProbeUiState.Loading -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.home_analyzing),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    is PlaylistProbeUiState.Error -> {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    is PlaylistProbeUiState.Success -> {
                        val playlist: PlaylistProbeResult = state.result
                        val archivedCount = playlist.items.count { it.isAlreadyDownloaded }
                        val filteredItems = playlist.items.filter { item ->
                            val matchesArchived = !hideAlreadyDownloaded || !item.isAlreadyDownloaded
                            val matchesQuery = searchQuery.isBlank() ||
                                item.title.contains(searchQuery.trim(), ignoreCase = true) ||
                                item.index.toString() == searchQuery.trim()
                            matchesArchived && matchesQuery
                        }

                        // Playlist Header + Smart Selection Toolbar
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.playlistTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${playlist.channel} • ${stringResource(R.string.playlist_items_count, playlist.items.size)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.playlist_selected_counter,
                                                    selectedIndices.size,
                                                    playlist.items.size
                                                ),
                                                style = MonoDataStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    // Smart toolbar chips & buttons
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                selectedIndices = filteredItems.map { it.index }.toSet()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.testTag("playlist_select_all_button")
                                        ) {
                                            Text(stringResource(R.string.playlist_select_all))
                                        }
                                        OutlinedButton(
                                            onClick = { selectedIndices = emptySet() },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.testTag("playlist_clear_selection_button")
                                        ) {
                                            Text(stringResource(R.string.playlist_clear_selection))
                                        }
                                        FilterChip(
                                            selected = hideAlreadyDownloaded,
                                            onClick = { hideAlreadyDownloaded = !hideAlreadyDownloaded },
                                            shape = RoundedCornerShape(14.dp),
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.VisibilityOff,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text("${stringResource(R.string.playlist_hide_downloaded)} ($archivedCount)")
                                            },
                                            modifier = Modifier.testTag("playlist_hide_downloaded_chip")
                                        )
                                    }

                                    // Search by name inside playlist
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text(stringResource(R.string.playlist_search_hint)) },
                                        leadingIcon = {
                                            Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("playlist_search_input")
                                    )

                                    // Quick Index Range input (e.g., 1-25 or 1-10, 15, 20-25)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = rangeInput,
                                            onValueChange = { rangeInput = it },
                                            placeholder = { Text(stringResource(R.string.playlist_range_hint)) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("playlist_range_input")
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                val parsed = TextAndUrlUtils.parseIndexRange(rangeInput, playlist.items.size)
                                                if (parsed.isNotEmpty()) {
                                                    selectedIndices = parsed
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .testTag("playlist_apply_range_button")
                                        ) {
                                            Text(stringResource(R.string.playlist_apply_range))
                                        }
                                    }
                                }
                            }
                        }

                        // Unified Quality, Audio & Subtitle Settings Card
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.share_sheet_quality_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            MediaFormatPreset.VIDEO_2160P_4K,
                                            MediaFormatPreset.VIDEO_1440P_2K,
                                            MediaFormatPreset.VIDEO_1080P_MP4,
                                            MediaFormatPreset.VIDEO_720P_MP4,
                                            MediaFormatPreset.VIDEO_480P_MP4,
                                            MediaFormatPreset.VIDEO_360P_MP4,
                                            MediaFormatPreset.AUDIO_MP3_320K
                                        ).forEach { preset ->
                                            FilterChip(
                                                selected = selectedPreset == preset,
                                                onClick = { selectedPreset = preset },
                                                label = { Text(stringResource(preset.titleResId())) },
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.sub_section_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        SubtitlePreset.entries.forEach { sub ->
                                            FilterChip(
                                                selected = selectedSubtitle == sub,
                                                onClick = { selectedSubtitle = sub },
                                                label = { Text(stringResource(sub.labelResId())) },
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.audio_section_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AudioTrackPreset.entries.forEach { audio ->
                                            FilterChip(
                                                selected = selectedAudio == audio,
                                                onClick = { selectedAudio = audio },
                                                label = { Text(stringResource(audio.labelResId())) },
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                        }
                                    }

                                    PlaylistSwitchRow(
                                        label = stringResource(R.string.sub_auto_subs_toggle),
                                        checked = includeAutoSubs,
                                        onCheckedChange = { includeAutoSubs = it }
                                    )
                                    PlaylistSwitchRow(
                                        label = stringResource(R.string.playlist_use_subfolder),
                                        checked = useSubfolder,
                                        onCheckedChange = { useSubfolder = it }
                                    )
                                    PlaylistSwitchRow(
                                        label = stringResource(R.string.playlist_auto_numbering),
                                        checked = autoNumbering,
                                        onCheckedChange = { autoNumbering = it }
                                    )
                                    PlaylistSwitchRow(
                                        label = stringResource(R.string.playlist_skip_downloaded),
                                        checked = skipDownloaded,
                                        onCheckedChange = { skipDownloaded = it }
                                    )

                                    Button(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val chosen = playlist.items.filter { it.index in selectedIndices }
                                            forgeViewModel.enqueuePlaylistSelection(
                                                playlist = playlist,
                                                selectedItems = chosen,
                                                preset = selectedPreset,
                                                audioPreset = selectedAudio,
                                                subtitlePreset = selectedSubtitle,
                                                includeAutoSubs = includeAutoSubs,
                                                saveFolder = themeSettings.defaultSaveFolder,
                                                useSubfolder = useSubfolder,
                                                autoNumbering = autoNumbering,
                                                skipDownloaded = skipDownloaded
                                            )
                                            onDownloadsQueued()
                                        },
                                        enabled = selectedIndices.isNotEmpty(),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("playlist_download_selected_button")
                                    ) {
                                        Icon(imageVector = Icons.Filled.Download, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.playlist_download_selected, selectedIndices.size),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Interactive Video List with Already Downloaded Badge
                        items(filteredItems, key = { it.index }) { item ->
                            val isChecked = item.index in selectedIndices
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIndices = if (isChecked) {
                                            selectedIndices - item.index
                                        } else {
                                            selectedIndices + item.index
                                        }
                                    },
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(
                                    1.dp,
                                    if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedIndices = if (checked) {
                                                selectedIndices + item.index
                                            } else {
                                                selectedIndices - item.index
                                            }
                                        }
                                    )
                                    if (!item.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 78.dp, height = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = String.format("%02d. %s", item.index, item.title),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.durationLabel,
                                                style = MonoDataStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (item.isAlreadyDownloaded) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CheckCircle,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = stringResource(R.string.playlist_already_downloaded_badge),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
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
                }
            }
        }
    }
}

@Composable
private fun PlaylistSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
