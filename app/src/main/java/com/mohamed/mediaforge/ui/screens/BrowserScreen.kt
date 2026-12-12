package com.mohamed.mediaforge.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.ui.share.YouTubeShareBottomSheetContent
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.VideoProbeUiState

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    forgeViewModel: ForgeViewModel,
    themeSettings: ThemeSettings,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val probeState by forgeViewModel.videoProbeState.collectAsStateWithLifecycle()
    val savedFolders by forgeViewModel.savedFolders.collectAsStateWithLifecycle()

    var addressText by remember { mutableStateOf("https://m.youtube.com") }
    var currentUrl by remember { mutableStateOf("https://m.youtube.com") }
    var pageProgress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val detectedMediaUrls = remember { mutableStateListOf<String>() }
    var showDetectedPicker by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }

    fun recordCandidate(url: String) {
        val lower = url.lowercase()
        val isMedia = lower.contains(".mp4") ||
            lower.contains(".m3u8") ||
            lower.contains(".mpd") ||
            lower.contains(".webm") ||
            lower.contains(".mp3") ||
            lower.contains(".m4a") ||
            lower.contains("videoplayback") ||
            lower.contains("youtube.com/watch") ||
            lower.contains("youtu.be/") ||
            lower.contains("tiktok.com/") ||
            lower.contains("instagram.com/reel") ||
            lower.contains("facebook.com/watch")
        if (isMedia && url !in detectedMediaUrls && detectedMediaUrls.size < 30) {
            detectedMediaUrls.add(0, url)
        }
    }

    fun openGrabSheet(targetUrl: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        forgeViewModel.probeVideo(targetUrl)
        showDetectedPicker = false
        showShareSheet = true
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Browser URL Toolbar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            modifier = Modifier.testTag("browser_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_browser_back)
                            )
                        }
                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            placeholder = { Text(stringResource(R.string.browser_url_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val target = normalizeBrowserInput(addressText)
                                        addressText = target
                                        webViewRef?.loadUrl(target)
                                    },
                                    modifier = Modifier.testTag("browser_go_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_address_input")
                        )
                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.testTag("browser_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_browser_reload)
                            )
                        }
                    }

                    if (pageProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { pageProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                    }
                }
            }

            // Embedded WebView with Media Stream Sniffer
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = true
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                url?.let {
                                    currentUrl = it
                                    addressText = it
                                    recordCandidate(it)
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString()
                                if (!reqUrl.isNullOrBlank()) {
                                    post { recordCandidate(reqUrl) }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }
                        loadUrl(currentUrl)
                        webViewRef = this
                    }
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                    if (webViewRef === view) webViewRef = null
                }
            )
        }

        // Floating Media Sniffer Pill FAB
        ExtendedFloatingActionButton(
            onClick = {
                if (detectedMediaUrls.size > 1) {
                    showDetectedPicker = true
                } else {
                    openGrabSheet(detectedMediaUrls.firstOrNull() ?: currentUrl)
                }
            },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("browser_grab_fab")
        ) {
            Icon(imageVector = Icons.Filled.Download, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (detectedMediaUrls.isNotEmpty()) {
                    stringResource(R.string.browser_grab_detected, detectedMediaUrls.size)
                } else {
                    stringResource(R.string.browser_grab_current_page)
                },
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showDetectedPicker) {
        ModalBottomSheet(
            onDismissRequest = { showDetectedPicker = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.browser_detected_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(280.dp)
                ) {
                    item {
                        DetectedUrlRow(
                            label = stringResource(R.string.browser_grab_current_page),
                            url = currentUrl,
                            onClick = { openGrabSheet(currentUrl) }
                        )
                    }
                    items(detectedMediaUrls) { candidate ->
                        DetectedUrlRow(
                            label = candidate.substringBefore('?').substringAfterLast('/').ifBlank { "Stream" },
                            url = candidate,
                            onClick = { openGrabSheet(candidate) }
                        )
                    }
                }
            }
        }
    }

    if (showShareSheet && probeState !is VideoProbeUiState.Idle) {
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
                probeState = probeState,
                defaultSaveFolder = themeSettings.defaultSaveFolder,
                allowAv01 = themeSettings.allowAv01,
                cookiesFilePath = themeSettings.cookiesFilePath,
                savedFolders = savedFolders,
                onSaveCustomFolder = forgeViewModel::addSavedFolder,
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
private fun DetectedUrlRow(
    label: String,
    url: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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

private fun normalizeBrowserInput(raw: String): String {
    val trimmed = raw.trim()
    return when {
        trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
        trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
        else -> "https://m.youtube.com/results?search_query=${trimmed.replace(" ", "+")}"
    }
}
