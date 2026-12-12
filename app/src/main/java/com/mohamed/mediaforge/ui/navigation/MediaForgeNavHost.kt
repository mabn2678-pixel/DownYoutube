package com.mohamed.mediaforge.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.ui.screens.DownloadsScreen
import com.mohamed.mediaforge.ui.screens.HomeScreen
import com.mohamed.mediaforge.ui.screens.LocalLibraryScreen
import com.mohamed.mediaforge.ui.screens.PlaylistDownloaderScreen
import com.mohamed.mediaforge.ui.screens.SettingsAndStudioScreen
import com.mohamed.mediaforge.ui.screens.YouTubeBrowserScreen
import com.mohamed.mediaforge.ui.screens.YouTubeCookieManagerScreen
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.ThemeViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object BrowserRoute

@Serializable
data object DownloadsRoute

@Serializable
data object StudioRoute

@Serializable
data class PlaylistRoute(val playlistUrl: String = "")

@Serializable
data object LocalLibraryRoute

@Serializable
data object CookieManagerRoute

private data class MainNavTab(
    val route: Any,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    MainNavTab(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home"
    ),
    MainNavTab(
        route = BrowserRoute,
        labelRes = R.string.nav_browser,
        selectedIcon = Icons.Filled.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_tab_browser"
    ),
    MainNavTab(
        route = DownloadsRoute,
        labelRes = R.string.nav_downloads,
        selectedIcon = Icons.Filled.Download,
        unselectedIcon = Icons.Outlined.Download,
        testTag = "nav_tab_downloads"
    ),
    MainNavTab(
        route = StudioRoute,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_studio"
    )
)

@Composable
fun MainScreen(
    themeSettings: ThemeSettings,
    themeViewModel: ThemeViewModel,
    forgeViewModel: ForgeViewModel = hiltViewModel(),
    pendingPlaylistUrl: String? = null,
    onPlaylistUrlConsumed: () -> Unit = {},
    onEnterPip: () -> Boolean = { false }
) {
    val navController = rememberNavController()
    val haptic = LocalHapticFeedback.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    androidx.compose.runtime.LaunchedEffect(pendingPlaylistUrl) {
        if (pendingPlaylistUrl != null) {
            navController.navigate(PlaylistRoute(pendingPlaylistUrl))
            onPlaylistUrlConsumed()
        }
    }

    val allTasks by forgeViewModel.allTasks.collectAsStateWithLifecycle()
    val activeCount = allTasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.ANALYZING ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.PROCESSING_FFMPEG
    }

    val isFullScreenSubRoute = currentDestination?.hasRoute(PlaylistRoute::class) == true ||
        currentDestination?.hasRoute(LocalLibraryRoute::class) == true ||
        currentDestination?.hasRoute(CookieManagerRoute::class) == true
    val isHomeScreen = currentDestination?.hasRoute(HomeRoute::class) == true

    fun navigateToTab(route: Any) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Smooth Back handling: return to Home tab from secondary tabs before exiting
    BackHandler(enabled = !isHomeScreen && !isFullScreenSubRoute) {
        navigateToTab(HomeRoute)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail && !isFullScreenSubRoute) {
                    SquirclePillNavigationBar(
                        tabs = mainTabs,
                        isSelected = { tab -> currentDestination?.hasRoute(tab.route::class) == true },
                        activeDownloadCount = activeCount,
                        onSelect = { navigateToTab(it.route) }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isFullScreenSubRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        activeDownloadCount = activeCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            forgeViewModel = forgeViewModel,
                            themeSettings = themeSettings,
                            onOpenPlaylist = { playlistUrl ->
                                navController.navigate(PlaylistRoute(playlistUrl))
                            },
                            onNavigateToDownloads = { navigateToTab(DownloadsRoute) }
                        )
                    }

                    composable<BrowserRoute> {
                        YouTubeBrowserScreen(
                            forgeViewModel = forgeViewModel,
                            themeSettings = themeSettings,
                            onOpenPlaylist = { playlistUrl ->
                                navController.navigate(PlaylistRoute(playlistUrl))
                            },
                            onEnterPip = onEnterPip
                        )
                    }

                    composable<DownloadsRoute> {
                        DownloadsScreen(
                            forgeViewModel = forgeViewModel,
                            onOpenLocalLibrary = { navController.navigate(LocalLibraryRoute) }
                        )
                    }

                    composable<StudioRoute> {
                        SettingsAndStudioScreen(
                            forgeViewModel = forgeViewModel,
                            themeViewModel = themeViewModel,
                            themeSettings = themeSettings,
                            onOpenCookieManager = { navController.navigate(CookieManagerRoute) },
                            onOpenLocalLibrary = { navController.navigate(LocalLibraryRoute) }
                        )
                    }

                    composable<PlaylistRoute> { entry ->
                        val args = entry.toRoute<PlaylistRoute>()
                        PlaylistDownloaderScreen(
                            playlistUrl = args.playlistUrl,
                            forgeViewModel = forgeViewModel,
                            themeSettings = themeSettings,
                            onBack = { navController.popBackStack() },
                            onDownloadsQueued = {
                                navController.popBackStack()
                                navigateToTab(DownloadsRoute)
                            }
                        )
                    }

                    composable<LocalLibraryRoute> {
                        LocalLibraryScreen(
                            forgeViewModel = forgeViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<CookieManagerRoute> {
                        YouTubeCookieManagerScreen(
                            themeSettings = themeSettings,
                            themeViewModel = themeViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom Material 3 Bottom NavigationBar with a Primary Burgundy Squircle Pill
 * (RoundedCornerShape(16.dp)) active indicator and generous 48dp+ touch targets.
 */
@Composable
private fun SquirclePillNavigationBar(
    tabs: List<MainNavTab>,
    isSelected: (MainNavTab) -> Boolean,
    activeDownloadCount: Int,
    onSelect: (MainNavTab) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = isSelected(tab)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelect(tab) }
                        .padding(vertical = 4.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        TabIconWithBadge(
                            tab = tab,
                            selected = selected,
                            activeDownloadCount = activeDownloadCount,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainNavTab,
    selected: Boolean,
    activeDownloadCount: Int,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab.route == DownloadsRoute && activeDownloadCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ) {
                    Text(activeDownloadCount.toString())
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(tab.labelRes),
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(tab.labelRes),
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}
