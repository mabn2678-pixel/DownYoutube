package com.mohamed.mediaforge.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.domain.model.DownloadTask
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.router.SmartRouteTarget
import com.mohamed.mediaforge.ui.locale.labelResId
import com.mohamed.mediaforge.ui.share.SharePopupActivity
import com.mohamed.mediaforge.ui.share.YouTubeShareBottomSheetContent
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.VideoProbeUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    forgeViewModel: ForgeViewModel,
    themeSettings: ThemeSettings,
    onOpenPlaylist: (String) -> Unit,
    onNavigateToDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val urlInput by forgeViewModel.urlInput.collectAsStateWithLifecycle()
    val engineInitState by forgeViewModel.engineInitState.collectAsStateWithLifecycle()
    val allTasks by forgeViewModel.allTasks.collectAsStateWithLifecycle()
    val savedFolders by forgeViewModel.savedFolders.collectAsStateWithLifecycle()
    val videoProbeState by forgeViewModel.videoProbeState.collectAsStateWithLifecycle()
    val statusBanner by forgeViewModel.statusBanner.collectAsStateWithLifecycle()

    var showShareSheet by remember { mutableStateOf(false) }

    val activeTasks = remember(allTasks) {
        allTasks.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.ANALYZING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PROCESSING_FFMPEG
        }
    }

    val detectedRoute = remember(urlInput) { forgeViewModel.routeUrl(urlInput) }

    val queuedFmt = stringResource(R.string.forge_queued_banner)
    val invalidUrlMsg = stringResource(R.string.error_invalid_url)
    val emptyClipboardMsg = stringResource(R.string.error_clipboard_empty)

    LaunchedEffect(statusBanner) {
        statusBanner?.let { label ->
            snackbarHostState.showSnackbar(String.format(queuedFmt, label))
            forgeViewModel.clearBanner()
        }
    }

    fun triggerSmartRoute(raw: String) {
        val target = forgeViewModel.routeUrl(raw)
        if (target == null) {
            scope.launch { snackbarHostState.showSnackbar(invalidUrlMsg) }
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (target) {
            is SmartRouteTarget.YouTubePlaylist -> {
                onOpenPlaylist(target.normalizedUrl)
            }
            is SmartRouteTarget.YouTubeVideo,
            is SmartRouteTarget.DirectWebMedia -> {
                forgeViewModel.probeVideo(target.normalizedUrl)
                showShareSheet = true
            }
            is SmartRouteTarget.SocialMedia -> {
                forgeViewModel.probeVideo(target.normalizedUrl)
                showShareSheet = true
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_forge_banner_1797112838182),
                            contentDescription = stringResource(R.string.cd_banner_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                val coreVer = when (val st = engineInitState) {
                                    is EngineInitState.Ready -> st.ytDlpVersion
                                    is EngineInitState.Initializing -> "INIT"
                                    else -> "FALLBACK"
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.forge_core_version, coreVer),
                                        style = MonoDataStyle,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            // Smart Router URL Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.home_smart_router_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            detectedRoute?.let { route ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = when (route) {
                                            is SmartRouteTarget.YouTubePlaylist -> "${route.platform.shortTag} PLAYLIST"
                                            else -> route.platform.displayName
                                        },
                                        style = MonoDataStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = forgeViewModel::updateUrlInput,
                            placeholder = { Text(stringResource(R.string.home_url_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            trailingIcon = {
                                Row {
                                    if (urlInput.isNotEmpty()) {
                                        IconButton(
                                            onClick = { forgeViewModel.updateUrlInput("") },
                                            modifier = Modifier.testTag("home_clear_url_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Clear,
                                                contentDescription = stringResource(R.string.cd_clear_url)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty().trim()
                                            if (clip.isBlank()) {
                                                scope.launch { snackbarHostState.showSnackbar(emptyClipboardMsg) }
                                            } else {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                forgeViewModel.updateUrlInput(clip)
                                            }
                                        },
                                        modifier = Modifier.testTag("home_paste_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentPaste,
                                            contentDescription = stringResource(R.string.cd_paste_url)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { triggerSmartRoute(urlInput) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("home_analyze_route_button")
                            ) {
                                Icon(
                                    imageVector = if (detectedRoute is SmartRouteTarget.YouTubePlaylist) {
                                        Icons.Filled.PlaylistPlay
                                    } else {
                                        Icons.Filled.Search
                                    },
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (detectedRoute is SmartRouteTarget.YouTubePlaylist) {
                                        stringResource(R.string.home_open_playlist_action)
                                    } else {
                                        stringResource(R.string.home_analyze_action)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Social Media Direct aria2c 16x Turbo Button when social URL detected
                        AnimatedVisibility(visible = detectedRoute is SmartRouteTarget.SocialMedia) {
                            val social = detectedRoute as? SmartRouteTarget.SocialMedia
                            if (social != null) {
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        forgeViewModel.enqueueSocialQuickDownload(
                                            rawUrl = social.normalizedUrl,
                                            platform = social.platform,
                                            saveFolder = themeSettings.defaultSaveFolder
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("home_social_aria2c_button")
                                ) {
                                    Icon(imageVector = Icons.Filled.Bolt, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${stringResource(R.string.home_social_download_action)} • ${social.platform.displayName}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Preview Floating Translucent Share Popup Overlay
                        OutlinedButton(
                            onClick = {
                                val sample = urlInput.ifBlank { "https://www.youtube.com/watch?v=dQw4w9WgXcQ" }
                                val intent = Intent(context, SharePopupActivity::class.java).apply {
                                    putExtra(SharePopupActivity.EXTRA_PREVIEW_URL, sample)
                                }
                                context.startActivity(intent)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_preview_share_popup_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = stringResource(R.string.cd_open_share_preview)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.home_preview_share_sheet))
                        }
                    }
                }
            }

            // Social Media Unit Info Card (Facebook, Instagram, TikTok, X, VK)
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.home_social_unit_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_social_unit_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                MediaPlatform.YOUTUBE,
                                MediaPlatform.FACEBOOK,
                                MediaPlatform.INSTAGRAM,
                                MediaPlatform.TIKTOK,
                                MediaPlatform.X_TWITTER,
                                MediaPlatform.VK
                            ).forEach { platform ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = platform.displayName,
                                        style = MonoDataStyle,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Downloads Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_recent_active_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeTasks.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.forge_active_count_badge, activeTasks.size),
                                    style = MonoDataStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = onNavigateToDownloads,
                        modifier = Modifier.testTag("home_view_all_downloads_button")
                    ) {
                        Text(stringResource(R.string.home_view_all_downloads))
                    }
                }
            }

            if (activeTasks.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.forge_empty_queue_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.forge_empty_queue_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(activeTasks.take(3), key = { it.id }) { task ->
                    HomeActiveTaskCard(
                        task = task,
                        onCancel = { forgeViewModel.cancelTask(task.id) }
                    )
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

    if (showShareSheet && videoProbeState !is VideoProbeUiState.Idle) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showShareSheet = false
                forgeViewModel.clearVideoProbe()
            },
            sheetState = sheetState,
            dragHandle = null,
            containerColor = Color.Transparent
        ) {
            YouTubeShareBottomSheetContent(
                probeState = videoProbeState,
                defaultSaveFolder = themeSettings.defaultSaveFolder,
                allowAv01 = themeSettings.allowAv01,
                cookiesFilePath = themeSettings.cookiesFilePath,
                savedFolders = savedFolders,
                onSaveCustomFolder = forgeViewModel::addSavedFolder,
                onOpenFullPlaylist = { playlistUrl ->
                    showShareSheet = false
                    forgeViewModel.clearVideoProbe()
                    onOpenPlaylist(playlistUrl)
                },
                onStartDownload = { spec ->
                    forgeViewModel.enqueueDownload(spec)
                    showShareSheet = false
                    forgeViewModel.clearVideoProbe()
                },
                onDismiss = {
                    showShareSheet = false
                    forgeViewModel.clearVideoProbe()
                }
            )
        }
    }
}

@Composable
private fun HomeActiveTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${stringResource(task.status.labelResId())} • ${task.speedLabel} • ${stringResource(R.string.forge_eta_label, task.etaLabel)}",
                        style = MonoDataStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("home_cancel_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.cd_cancel_download),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            LinearProgressIndicator(
                progress = { task.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
    }
}
