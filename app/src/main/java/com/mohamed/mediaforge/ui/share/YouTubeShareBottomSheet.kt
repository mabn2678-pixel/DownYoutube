package com.mohamed.mediaforge.ui.share

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.data.local.entity.SavedFolderEntity
import com.mohamed.mediaforge.domain.model.AiQuickOption
import com.mohamed.mediaforge.domain.model.AudioTrackPreset
import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import com.mohamed.mediaforge.domain.model.VideoProbeResult
import com.mohamed.mediaforge.domain.model.VideoQualityOption
import com.mohamed.mediaforge.ui.locale.labelResId
import com.mohamed.mediaforge.ui.locale.titleResId
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import com.mohamed.mediaforge.ui.viewmodel.VideoProbeUiState
import com.mohamed.mediaforge.util.FilenameSanitizer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeShareBottomSheetContent(
    probeState: VideoProbeUiState,
    defaultSaveFolder: SaveFolderOption,
    allowAv01: Boolean,
    cookiesFilePath: String,
    savedFolders: List<SavedFolderEntity> = emptyList(),
    onSaveCustomFolder: (label: String, treeUri: String, displayPath: String) -> Unit = { _, _, _ -> },
    onOpenFullPlaylist: ((String) -> Unit)? = null,
    onStartDownload: (DownloadRequestSpec) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val probe: VideoProbeResult? = (probeState as? VideoProbeUiState.Success)?.result

    var editableFilename by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(MediaFormatPreset.VIDEO_1080P_MP4) }
    var containerFormat by remember { mutableStateOf("mp4") }
    var selectedSubtitle by remember { mutableStateOf(SubtitlePreset.ARABIC) }
    var lastActiveSubtitle by remember { mutableStateOf(SubtitlePreset.ARABIC) }
    var includeAutoSubs by remember { mutableStateOf(true) }
    var selectedAudio by remember { mutableStateOf(AudioTrackPreset.ORIGINAL) }
    var selectedAiOption by remember { mutableStateOf(AiQuickOption.SKIP) }
    var selectedFolder by remember { mutableStateOf(defaultSaveFolder) }
    var selectedCustomSubfolder by remember { mutableStateOf<String?>(null) }

    var subtitlesExpanded by remember { mutableStateOf(true) }
    var audioExpanded by remember { mutableStateOf(false) }
    var clipExpanded by remember { mutableStateOf(false) }
    var clipStart by remember { mutableStateOf("") }
    var clipEnd by remember { mutableStateOf("") }
    var playlistChoiceDismissed by remember { mutableStateOf(false) }

    // SAF Directory Picker (Storage Access Framework)
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val decoded = android.net.Uri.decode(treeUri.lastPathSegment.orEmpty())
            val label = decoded.substringAfterLast('/').substringAfterLast(':').ifBlank { "SAF_Folder" }
            val safeSub = FilenameSanitizer.sanitize(label, maxLength = 40)
            onSaveCustomFolder(safeSub, treeUri.toString(), decoded.ifBlank { safeSub })
            selectedFolder = SaveFolderOption.CUSTOM
            selectedCustomSubfolder = safeSub
        }
    }

    LaunchedEffect(probe?.sanitizedFilename) {
        if (probe != null) {
            editableFilename = probe.sanitizedFilename
            if (probe.qualityOptions.none { it.preset == selectedPreset }) {
                selectedPreset = probe.qualityOptions.firstOrNull { it.preset == MediaFormatPreset.VIDEO_1080P_MP4 }?.preset
                    ?: probe.qualityOptions.firstOrNull()?.preset
                    ?: MediaFormatPreset.VIDEO_1080P_MP4
            }
        }
    }

    val qualityOptions = probe?.qualityOptions?.takeIf { it.isNotEmpty() } ?: defaultFallbackQualities()
    val selectedQualityOption = qualityOptions.firstOrNull { it.preset == selectedPreset }
    val selectedSizeBadge = selectedQualityOption?.formattedSize()

    val currentUrl = probe?.url
        ?: (probeState as? VideoProbeUiState.Loading)?.url
        ?: (probeState as? VideoProbeUiState.Error)?.url
        ?: ""
    val isPlaylistLink = (probe?.isPlaylist == true || currentUrl.contains("list=", ignoreCase = true)) &&
        !playlistChoiceDismissed &&
        onOpenFullPlaylist != null

    val srtPreviewNames = remember(editableFilename, selectedSubtitle, probe?.sanitizedFilename) {
        val base = editableFilename.ifBlank { probe?.sanitizedFilename ?: "MediaForge_Video" }
        FilenameSanitizer.buildSubtitlePreviewNames(base, selectedSubtitle)
    }

    fun buildSpec(
        preset: MediaFormatPreset = selectedPreset,
        subtitle: SubtitlePreset = selectedSubtitle,
        autoSubs: Boolean = includeAutoSubs,
        audio: AudioTrackPreset = selectedAudio
    ): DownloadRequestSpec {
        val platform = probe?.platform ?: MediaPlatform.YOUTUBE
        val title = probe?.title ?: editableFilename.ifBlank { "MediaForge Video" }
        val sanitizedName = FilenameSanitizer.sanitize(
            editableFilename.ifBlank { probe?.sanitizedFilename ?: title },
            platform
        )
        return DownloadRequestSpec(
            url = currentUrl,
            title = title,
            customFilename = sanitizedName,
            author = probe?.channel ?: platform.displayName,
            thumbnailUrl = probe?.thumbnailUrl,
            platform = platform,
            preset = preset,
            saveFolder = selectedFolder,
            customSubfolder = selectedCustomSubfolder,
            audioPreset = audio,
            subtitlePreset = subtitle,
            includeAutoSubs = autoSubs,
            aiQuickOption = selectedAiOption,
            useAria2c = platform.isSocialPlatform,
            isSocialImpersonate = platform.isSocialPlatform,
            embedChapters = true,
            allowAv01 = allowAv01,
            cookiesFilePath = cookiesFilePath,
            clipStart = clipStart.trim().ifBlank { null },
            clipEnd = clipEnd.trim().ifBlank { null },
            containerFormat = containerFormat
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = probe?.platform?.shortTag ?: "MF",
                            style = MonoDataStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.share_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("share_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_popup)
                    )
                }
            }

            // Playlist Detection Prompt ("This Video Only" vs "Open Full Playlist")
            AnimatedVisibility(visible = isPlaylistLink) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.share_playlist_detected),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { playlistChoiceDismissed = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_playlist_this_video_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.share_playlist_this_video),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenFullPlaylist?.invoke(currentUrl)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_playlist_open_full_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.share_playlist_open_full),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Video Preview Header with Shimmer Loading Skeleton
            AnimatedContent(
                targetState = probeState,
                label = "probe_preview_transition"
            ) { state ->
                when (state) {
                    is VideoProbeUiState.Loading -> ShimmerProbeCard(url = state.url)

                    is VideoProbeUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    is VideoProbeUiState.Success -> {
                        val item = state.result
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 108.dp, height = 66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    if (!item.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.78f),
                                        modifier = Modifier.padding(4.dp)
                                    ) {
                                        Text(
                                            text = item.durationLabel,
                                            style = MonoDataStyle,
                                            color = MaterialTheme.colorScheme.inverseOnSurface,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.channel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (item.chapters.isNotEmpty()) {
                                            Text(
                                                text = stringResource(
                                                    R.string.share_sheet_chapters_badge,
                                                    item.chapters.size
                                                ),
                                                style = MonoDataStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VideoProbeUiState.Idle -> Unit
                }
            }

            // Direct 1080p + Arabic .srt One-Tap Action
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStartDownload(
                        buildSpec(
                            preset = MediaFormatPreset.VIDEO_1080P_MP4,
                            subtitle = SubtitlePreset.ARABIC,
                            autoSubs = true,
                            audio = AudioTrackPreset.ORIGINAL
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("share_direct_1080p_ar_button")
            ) {
                Icon(imageVector = Icons.Filled.Bolt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.share_sheet_direct_1080p_ar),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Editable Sanitized Filename (shared between video & separate .srt)
            OutlinedTextField(
                value = editableFilename,
                onValueChange = { editableFilename = it },
                label = { Text(stringResource(R.string.share_sheet_filename_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_filename_input")
            )

            // Resolution + Exact MB + FPS Chips + Container Selector (MP4 / MKV)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.share_sheet_quality_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!selectedPreset.isAudioOnly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("mp4", "mkv").forEach { fmt ->
                            FilterChip(
                                selected = containerFormat == fmt,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    containerFormat = fmt
                                },
                                shape = RoundedCornerShape(10.dp),
                                label = { Text(fmt.uppercase(), style = MonoDataStyle) },
                                modifier = Modifier.testTag("share_container_$fmt")
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                qualityOptions.forEach { opt ->
                    val selected = selectedPreset == opt.preset
                    val fpsSuffix = opt.fps?.takeIf { it >= 50 }?.let { " ${it}fps" }.orEmpty()
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedPreset = opt.preset
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stringResource(opt.preset.titleResId())}$fpsSuffix",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = opt.formattedSize(),
                                    style = MonoDataStyle,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        modifier = Modifier.testTag("share_quality_${opt.preset.name.lowercase()}")
                    )
                }
            }

            // Collapsible FFmpeg Video Clipping (--download-sections "*start-end")
            val clipSummary = if (clipStart.isNotBlank() || clipEnd.isNotBlank()) {
                "${clipStart.ifBlank { "00:00" }} → ${clipEnd.ifBlank { "END" }}"
            } else {
                stringResource(R.string.share_clip_off)
            }
            ExpandableOptionCard(
                title = stringResource(R.string.share_clip_title),
                summary = clipSummary,
                icon = Icons.Filled.ContentCut,
                expanded = clipExpanded,
                onToggle = { clipExpanded = !clipExpanded },
                testTag = "share_clip_toggle_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = clipStart,
                        onValueChange = { clipStart = it },
                        label = { Text(stringResource(R.string.share_clip_start_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_clip_start_input")
                    )
                    OutlinedTextField(
                        value = clipEnd,
                        onValueChange = { clipEnd = it },
                        label = { Text(stringResource(R.string.share_clip_end_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_clip_end_input")
                    )
                }
            }

            // Expandable Separate Subtitles (.srt) Card: Master Switch + 7 Presets + Auto-Subs + Exact Filename Preview
            ExpandableOptionCard(
                title = stringResource(R.string.sub_section_title),
                summary = stringResource(selectedSubtitle.labelResId()),
                icon = Icons.Filled.Subtitles,
                expanded = subtitlesExpanded,
                onToggle = { subtitlesExpanded = !subtitlesExpanded },
                testTag = "share_subtitles_toggle_card"
            ) {
                // Master enable switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.sub_master_toggle),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = selectedSubtitle.isEnabled,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedSubtitle = if (enabled) {
                                lastActiveSubtitle.takeIf { it.isEnabled } ?: SubtitlePreset.ARABIC
                            } else {
                                SubtitlePreset.NONE
                            }
                        },
                        modifier = Modifier.testTag("share_sub_master_switch")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubtitlePreset.entries.forEach { subPreset ->
                        FilterChip(
                            selected = selectedSubtitle == subPreset,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSubtitle = subPreset
                                if (subPreset.isEnabled) lastActiveSubtitle = subPreset
                            },
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(stringResource(subPreset.labelResId())) },
                            modifier = Modifier.testTag("share_sub_${subPreset.name.lowercase()}")
                        )
                    }
                }

                if (selectedSubtitle.isEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.sub_auto_subs_toggle),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = includeAutoSubs,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                includeAutoSubs = it
                            },
                            modifier = Modifier.testTag("share_autosubs_switch")
                        )
                    }

                    // Exact final .srt filename preview beside the video
                    if (srtPreviewNames.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sub_preview_filename_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = srtPreviewNames.joinToString("  •  "),
                                    style = MonoDataStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Audio Tracks Card (7 exact combinations + --audio-multistreams badge)
            ExpandableOptionCard(
                title = stringResource(R.string.audio_section_title),
                summary = stringResource(selectedAudio.labelResId()),
                icon = Icons.Filled.GraphicEq,
                expanded = audioExpanded,
                onToggle = { audioExpanded = !audioExpanded },
                testTag = "share_audio_toggle_card"
            ) {
                if (selectedAudio.isMultiStream) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.audio_multistream_badge),
                            style = MonoDataStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioTrackPreset.entries.forEach { audioPreset ->
                        FilterChip(
                            selected = selectedAudio == audioPreset,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedAudio = audioPreset
                            },
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(stringResource(audioPreset.labelResId())) },
                            modifier = Modifier.testTag("share_audio_${audioPreset.name.lowercase()}")
                        )
                    }
                }
            }

            // Quick AI Tag Row (4 options)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.ai_quick_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiQuickOption.entries.forEach { opt ->
                    FilterChip(
                        selected = selectedAiOption == opt,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedAiOption = opt
                        },
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(opt.labelResId())) },
                        modifier = Modifier.testTag("share_ai_${opt.name.lowercase()}")
                    )
                }
            }

            // Quick Save Folders + Room Favorite Folders + SAF Picker Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.folder_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    SaveFolderOption.DOWNLOADS,
                    SaveFolderOption.MOVIES,
                    SaveFolderOption.COURSES
                ).forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder && selectedCustomSubfolder == null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFolder = folder
                            selectedCustomSubfolder = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(folder.labelResId())) },
                        modifier = Modifier.testTag("share_folder_${folder.name.lowercase()}")
                    )
                }

                savedFolders.take(4).forEach { saved ->
                    val isSel = selectedFolder == SaveFolderOption.CUSTOM && selectedCustomSubfolder == saved.label
                    FilterChip(
                        selected = isSel,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFolder = SaveFolderOption.CUSTOM
                            selectedCustomSubfolder = saved.label
                        },
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(saved.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }

                AssistChip(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        runCatching { safFolderLauncher.launch(null) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.folder_pick_saf)) },
                    modifier = Modifier.testTag("share_folder_pick_saf_button")
                )
            }

            // Prominent Primary Start Download CTA displaying total size
            val ctaLabel = if (!selectedSizeBadge.isNullOrBlank() && selectedSizeBadge != "-- MB") {
                stringResource(R.string.share_sheet_start_download_size, selectedSizeBadge)
            } else {
                stringResource(R.string.share_sheet_start_download)
            }

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStartDownload(buildSpec())
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("share_start_download_button")
            ) {
                Icon(imageVector = Icons.Filled.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ShimmerProbeCard(url: String) {
    val transition = rememberInfiniteTransition(label = "shimmer_probe")
    val shimmerOffset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        start = Offset(shimmerOffset - 300f, 0f),
        end = Offset(shimmerOffset, 200f)
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 108.dp, height = 66.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(shimmerBrush)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(shimmerBrush)
                    )
                    Text(
                        text = stringResource(R.string.home_analyzing),
                        style = MonoDataStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = url,
                style = MonoDataStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpandableOptionCard(
    title: String,
    summary: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    content()
                }
            }
        }
    }
}

private fun defaultFallbackQualities(): List<VideoQualityOption> = listOf(
    VideoQualityOption(MediaFormatPreset.VIDEO_2160P_4K, 2160, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_1440P_2K, 1440, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_1080P_MP4, 1080, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_720P_MP4, 720, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_480P_MP4, 480, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_360P_MP4, 360, null),
    VideoQualityOption(MediaFormatPreset.VIDEO_240P_MP4, 240, null),
    VideoQualityOption(MediaFormatPreset.AUDIO_MP3_320K, null, null),
    VideoQualityOption(MediaFormatPreset.AUDIOBOOK_LRC, null, null)
)
