package com.mohamed.mediaforge.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.core.adblock.AdblockWebViewBridge
import com.mohamed.mediaforge.service.BrowserBackgroundMediaService
import com.mohamed.mediaforge.ui.share.YouTubeShareBottomSheetContent
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.AdblockViewModel
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.VideoProbeUiState
import kotlinx.coroutines.launch
import java.util.UUID

private data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val parentTabId: String? = null,
    val title: String = "YouTube",
    val url: String = "https://m.youtube.com",
    val blockedCount: Int = 0
)

/**
 * Chrome-like Ad-Free YouTube Browser powered by brave/adblock-rust JNI:
 * - Smart Omnibox + 2-column Tab Grid with `parentTabId` back-navigation tracking
 * - 3 AdBlock hooks (shouldInterceptRequest + ServiceWorker, DocumentStart JS, Post-DOM MutationObserver)
 * - Shields Icon with live per-page blocked counter & per-site toggle
 * - Smart Floating Download FAB -> YouTubeShareBottomSheet / PlaylistDownloaderScreen
 * - Background Playback (Page Visibility override + Foreground Media Notification) & PiP
 * - Automatic CookieManager -> YouTubeCookieManager sync for `yt-dlp`
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeBrowserScreen(
    forgeViewModel: ForgeViewModel,
    themeSettings: ThemeSettings,
    adblockViewModel: AdblockViewModel = hiltViewModel(),
    onOpenPlaylist: (String) -> Unit = {},
    onEnterPip: () -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val probeState by forgeViewModel.videoProbeState.collectAsStateWithLifecycle()
    val savedFolders by forgeViewModel.savedFolders.collectAsStateWithLifecycle()
    val adblockSettings by adblockViewModel.adblockSettings.collectAsStateWithLifecycle()
    val adblockStatus by adblockViewModel.adblockStatus.collectAsStateWithLifecycle()
    val adblockEngine = adblockViewModel.adblockEngine

    val tabs = remember { mutableStateListOf(BrowserTab()) }
    var activeTabId by remember { mutableStateOf(tabs.first().id) }
    var showTabGrid by remember { mutableStateOf(false) }
    var showShieldsSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var backgroundPlaybackEnabled by remember { mutableStateOf(true) }

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    var addressText by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val currentHost = remember(activeTab.url) {
        runCatching { Uri.parse(activeTab.url).host.orEmpty().removePrefix("www.").removePrefix("m.") }
            .getOrDefault("")
    }
    val isShieldActiveForCurrentHost = remember(adblockSettings, currentHost) {
        adblockSettings.globalEnabled && currentHost !in adblockSettings.disabledHosts
    }

    val isYouTubePlaylist = remember(activeTab.url) {
        activeTab.url.contains("list=", ignoreCase = true) &&
            !activeTab.url.contains("watch?v=", ignoreCase = true)
    }
    val isYouTubeMediaPage = remember(activeTab.url) {
        val lower = activeTab.url.lowercase()
        lower.contains("youtube.com/watch") ||
            lower.contains("youtube.com/shorts/") ||
            lower.contains("youtu.be/") ||
            lower.contains("list=") ||
            lower.contains("music.youtube.com/watch") ||
            lower.contains("tiktok.com/") ||
            lower.contains("instagram.com/reel") ||
            lower.contains("facebook.com/watch")
    }

    val cookiesSyncedMsg = stringResource(R.string.browser_cookies_synced)

    fun updateActiveTab(transform: (BrowserTab) -> BrowserTab) {
        val idx = tabs.indexOfFirst { it.id == activeTabId }
        if (idx >= 0) {
            tabs[idx] = transform(tabs[idx])
        }
    }

    fun openNewTab(url: String = "https://m.youtube.com", parentId: String? = activeTab.id) {
        val created = BrowserTab(parentTabId = parentId, url = url, title = "YouTube")
        tabs.add(created)
        activeTabId = created.id
        addressText = created.url
        showTabGrid = false
        webViewRef?.loadUrl(created.url)
    }

    fun closeTab(tabId: String) {
        if (tabs.size <= 1) {
            val fresh = BrowserTab()
            tabs[0] = fresh
            activeTabId = fresh.id
            addressText = fresh.url
            webViewRef?.loadUrl(fresh.url)
            return
        }
        val closing = tabs.firstOrNull { it.id == tabId } ?: return
        val parentTarget = closing.parentTabId?.takeIf { pid -> tabs.any { it.id == pid && it.id != tabId } }
        tabs.removeAll { it.id == tabId }
        if (activeTabId == tabId) {
            val next = tabs.firstOrNull { it.id == parentTarget } ?: tabs.last()
            activeTabId = next.id
            addressText = next.url
            webViewRef?.loadUrl(next.url)
        }
    }

    // Install ServiceWorker AdBlock interceptor once
    LaunchedEffect(adblockEngine) {
        AdblockWebViewBridge.installServiceWorkerInterceptor(
            engine = adblockEngine,
            currentPageUrlProvider = { tabs.firstOrNull { it.id == activeTabId }?.url ?: "https://m.youtube.com" },
            onBlocked = {
                webViewRef?.post {
                    updateActiveTab { it.copy(blockedCount = it.blockedCount + 1) }
                }
            }
        )
    }

    // Manage Foreground Media Notification when Background Playback is enabled on a video page
    LaunchedEffect(backgroundPlaybackEnabled, isYouTubeMediaPage, activeTab.title) {
        if (backgroundPlaybackEnabled && isYouTubeMediaPage) {
            BrowserBackgroundMediaService.start(context, activeTab.title)
        } else if (!backgroundPlaybackEnabled) {
            BrowserBackgroundMediaService.stop(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            BrowserBackgroundMediaService.stop(context)
        }
    }

    // Chrome-like Back handling: Tab Grid -> WebView history -> parentTabId!
    val canHandleCustomBack = showTabGrid ||
        (webViewRef?.canGoBack() == true) ||
        (activeTab.parentTabId != null && tabs.size > 1)

    BackHandler(enabled = canHandleCustomBack) {
        when {
            showTabGrid -> showTabGrid = false
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            activeTab.parentTabId != null && tabs.size > 1 -> closeTab(activeTab.id)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Chrome-style Omnibox Toolbar with Shields Icon + Tab Counter
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (webViewRef?.canGoBack() == true) {
                                    webViewRef?.goBack()
                                } else if (activeTab.parentTabId != null && tabs.size > 1) {
                                    closeTab(activeTab.id)
                                }
                            },
                            modifier = Modifier.testTag("browser_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_browser_back)
                            )
                        }

                        // Smart Omnibox
                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            placeholder = { Text(stringResource(R.string.browser_url_hint), maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val target = normalizeOmniboxInput(addressText)
                                    addressText = target
                                    updateActiveTab { it.copy(url = target, blockedCount = 0) }
                                    showTabGrid = false
                                    webViewRef?.loadUrl(target)
                                }
                            ),
                            trailingIcon = {
                                IconButton(
                                    onClick = { webViewRef?.reload() },
                                    modifier = Modifier.testTag("browser_reload_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.cd_browser_reload),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_address_input")
                        )

                        // Shields Icon with live blocked counter badge
                        IconButton(
                            onClick = { showShieldsSheet = true },
                            modifier = Modifier.testTag("browser_shields_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (activeTab.blockedCount > 0 && isShieldActiveForCurrentHost) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ) {
                                            Text(
                                                text = if (activeTab.blockedCount > 99) "99+" else activeTab.blockedCount.toString(),
                                                style = MonoDataStyle
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isShieldActiveForCurrentHost) Icons.Filled.Shield else Icons.Outlined.Shield,
                                    contentDescription = stringResource(R.string.browser_shields_title),
                                    tint = if (isShieldActiveForCurrentHost) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Chrome-style Tab Switcher Counter Square
                        Surface(
                            onClick = { showTabGrid = !showTabGrid },
                            shape = RoundedCornerShape(10.dp),
                            color = if (showTabGrid) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.5.dp,
                                if (showTabGrid) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("browser_tabs_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tabs.size.toString(),
                                    style = MonoDataStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showTabGrid) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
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

            // Main Content: 2-Column Chrome Tab Grid OR Ad-Free WebView
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportMultipleWindows(true)

                            // Hook 2: Document-start YouTube scriptlets + Page Visibility override
                            AdblockWebViewBridge.attachDocumentStartScripts(
                                webView = this,
                                engine = adblockEngine,
                                backgroundPlaybackEnabled = backgroundPlaybackEnabled
                            )

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) {
                                        updateActiveTab { it.copy(title = title) }
                                    }
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (!url.isNullOrBlank()) {
                                        addressText = url
                                        updateActiveTab { it.copy(url = url) }
                                        if (view != null) {
                                            AdblockWebViewBridge.injectCosmeticCssAndObserver(
                                                webView = view,
                                                pageUrl = url,
                                                engine = adblockEngine,
                                                backgroundPlaybackEnabled = backgroundPlaybackEnabled
                                            )
                                        }
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) {
                                        addressText = url
                                        updateActiveTab {
                                            it.copy(
                                                url = url,
                                                title = view?.title?.takeIf { t -> t.isNotBlank() } ?: it.title
                                            )
                                        }
                                        // Hook 3: Post-DOM cosmetic CSS + MutationObserver
                                        if (view != null) {
                                            AdblockWebViewBridge.injectCosmeticCssAndObserver(
                                                webView = view,
                                                pageUrl = url,
                                                engine = adblockEngine,
                                                backgroundPlaybackEnabled = backgroundPlaybackEnabled
                                            )
                                        }
                                        // Auto-sync signed-in YouTube cookies from WebView -> yt-dlp
                                        if (url.contains("youtube.com", ignoreCase = true)) {
                                            CookieManager.getInstance().flush()
                                            adblockViewModel.syncYouTubeCookiesFromBrowser()
                                        }
                                    }
                                }

                                // Hook 1: Network AdBlock interception (HTTP 204 or redirectDataUrl)
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val srcUrl = tabs.firstOrNull { it.id == activeTabId }?.url ?: "https://m.youtube.com"
                                    val blockedResp = AdblockWebViewBridge.interceptRequest(
                                        engine = adblockEngine,
                                        request = request,
                                        sourcePageUrl = srcUrl,
                                        onBlocked = {
                                            post {
                                                updateActiveTab { it.copy(blockedCount = it.blockedCount + 1) }
                                            }
                                        }
                                    )
                                    return blockedResp ?: super.shouldInterceptRequest(view, request)
                                }
                            }

                            loadUrl(activeTab.url)
                            webViewRef = this
                        }
                    },
                    onRelease = { view ->
                        view.stopLoading()
                        view.destroy()
                        if (webViewRef === view) webViewRef = null
                    }
                )

                // Chrome-style 2-Column Tab Switcher Overlay
                if (showTabGrid) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.browser_tabs_title, tabs.size),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalButton(
                                    onClick = { openNewTab() },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("browser_new_tab_button")
                                ) {
                                    Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.browser_new_tab))
                                }
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(tabs, key = { it.id }) { tab ->
                                    val isCurrent = tab.id == activeTabId
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(132.dp)
                                            .clickable {
                                                activeTabId = tab.id
                                                addressText = tab.url
                                                showTabGrid = false
                                                webViewRef?.loadUrl(tab.url)
                                            },
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else MaterialTheme.colorScheme.surfaceContainer
                                        ),
                                        border = BorderStroke(
                                            if (isCurrent) 2.dp else 1.dp,
                                            if (isCurrent) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tab.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { closeTab(tab.id) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = stringResource(R.string.cd_close_popup),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = tab.url,
                                                    style = MonoDataStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.browser_blocked_short, tab.blockedCount),
                                                        style = MonoDataStyle,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

        // Smart Floating Download FAB: appears automatically on YouTube videos / playlists
        AnimatedVisibility(
            visible = !showTabGrid && isYouTubeMediaPage,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isYouTubePlaylist) {
                        onOpenPlaylist(activeTab.url)
                    } else {
                        forgeViewModel.probeVideo(activeTab.url)
                        showShareSheet = true
                    }
                },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("browser_grab_fab")
            ) {
                Icon(
                    imageVector = if (isYouTubePlaylist) Icons.Filled.PlaylistPlay else Icons.Filled.Download,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isYouTubePlaylist) {
                        stringResource(R.string.browser_download_playlist)
                    } else {
                        stringResource(R.string.browser_download_video)
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }

    // Shields & Playback Controls Sheet
    if (showShieldsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showShieldsSheet = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.browser_shields_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = currentHost.ifBlank { "youtube.com" },
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isShieldActiveForCurrentHost,
                        onCheckedChange = {
                            if (currentHost.isNotBlank()) {
                                adblockViewModel.toggleShieldForHost(currentHost)
                                webViewRef?.reload()
                            }
                        },
                        modifier = Modifier.testTag("browser_site_shield_switch")
                    )
                }

                // Live Blocked Counter Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.browser_blocked_count_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${activeTab.blockedCount}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = if (adblockStatus.isNativeRustActive) "Rust adblock-rust" else "Shield Active",
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Background Audio Playback Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.browser_bg_playback_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.browser_bg_playback_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = backgroundPlaybackEnabled,
                        onCheckedChange = { enabled ->
                            backgroundPlaybackEnabled = enabled
                            if (enabled) {
                                BrowserBackgroundMediaService.start(context, activeTab.title)
                            } else {
                                BrowserBackgroundMediaService.stop(context)
                            }
                        },
                        modifier = Modifier.testTag("browser_bg_playback_switch")
                    )
                }

                // PiP + Cookie Sync Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            showShieldsSheet = false
                            onEnterPip()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_pip_button")
                    ) {
                        Icon(imageVector = Icons.Filled.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.browser_pip_button))
                    }

                    OutlinedButton(
                        onClick = {
                            adblockViewModel.syncYouTubeCookiesFromBrowser { count ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (count > 0) "$cookiesSyncedMsg ($count)"
                                        else context.getString(R.string.cookies_invalid_error)
                                    )
                                }
                            }
                            showShieldsSheet = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_sync_cookies_button")
                    ) {
                        Icon(imageVector = Icons.Filled.Cookie, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.browser_sync_cookies_button))
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Native YouTubeShareBottomSheet triggered by the Smart Floating Download FAB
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

private fun normalizeOmniboxInput(raw: String): String {
    val trimmed = raw.trim()
    return when {
        trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
        trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
        else -> "https://m.youtube.com/results?search_query=${Uri.encode(trimmed)}"
    }
}
