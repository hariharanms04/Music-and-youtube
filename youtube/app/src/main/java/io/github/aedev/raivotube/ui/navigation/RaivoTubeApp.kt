package io.github.aedev.raivotube.ui.navigation

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.aedev.raivotube.data.download.VideoDownloadManager
import io.github.aedev.raivotube.data.local.VideoLibraryRepository
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import io.github.aedev.raivotube.ui.components.MiniVideoPlayerBar
import io.github.aedev.raivotube.ui.screens.ChannelScreen
import io.github.aedev.raivotube.ui.screens.HomeScreen
import io.github.aedev.raivotube.ui.screens.LibraryScreen
import io.github.aedev.raivotube.ui.screens.PlaylistScreen
import io.github.aedev.raivotube.ui.screens.SearchScreen
import io.github.aedev.raivotube.ui.screens.SettingsScreen
import io.github.aedev.raivotube.ui.screens.ShortsScreen
import io.github.aedev.raivotube.ui.screens.SubscriptionsScreen
import io.github.aedev.raivotube.ui.screens.WatchScreen
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.ui.viewmodel.ChannelViewModel
import io.github.aedev.raivotube.ui.viewmodel.HomeViewModel
import io.github.aedev.raivotube.ui.viewmodel.LibraryViewModel
import io.github.aedev.raivotube.ui.viewmodel.PlayerViewModel
import io.github.aedev.raivotube.ui.viewmodel.PlaylistViewModel
import io.github.aedev.raivotube.ui.viewmodel.SearchViewModel
import io.github.aedev.raivotube.ui.viewmodel.SettingsViewModel
import io.github.aedev.raivotube.ui.viewmodel.ShortsViewModel
import io.github.aedev.raivotube.ui.viewmodel.SubscriptionsViewModel
import kotlinx.coroutines.launch

sealed class TubeRoute(val route: String) {
    data object Home : TubeRoute("home")
    data object Shorts : TubeRoute("shorts")
    data object Subscriptions : TubeRoute("subscriptions")
    data object Library : TubeRoute("library")
    data object Search : TubeRoute("search")
    data object Settings : TubeRoute("settings")
    data object Channel : TubeRoute("channel/{channelId}") {
        fun build(channelId: String) = "channel/${Uri.encode(channelId)}"
    }
    data object Playlist : TubeRoute("playlist/{playlistId}") {
        fun build(playlistId: String) = "playlist/${Uri.encode(playlistId)}"
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val bottomTabs = listOf(
    BottomNavTab(TubeRoute.Home.route, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavTab(TubeRoute.Shorts.route, "Shorts", Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle),
    BottomNavTab(TubeRoute.Subscriptions.route, "Subscriptions", Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions),
    BottomNavTab(TubeRoute.Library.route, "Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
)

@Composable
fun RaivoTubeApp(
    playerViewModel: PlayerViewModel,
    streamResolver: VideoStreamResolver,
    libraryRepository: VideoLibraryRepository,
    downloadManager: VideoDownloadManager,
    inPipMode: Boolean,
    pendingChannelRoute: String?,
    onConsumeChannelRoute: () -> Unit,
    onEnterPip: () -> Unit,
    onPlayerBoundsChanged: (Rect) -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (!pendingChannelRoute.isNullOrBlank()) {
        navController.navigate(TubeRoute.Channel.build(pendingChannelRoute)) {
            launchSingleTop = true
        }
        onConsumeChannelRoute()
    }

    val isWatchOverlayVisible = playerUiState.isPlayerOpen && (!playerUiState.isMinimized || inPipMode)
    val showBottomBar = !inPipMode && !isWatchOverlayVisible && currentRoute in bottomTabs.map { it.route }

    val shareVideo: (String, String) -> Unit = { videoId, title ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "https://youtu.be/$videoId")
        }
        context.startActivity(Intent.createChooser(intent, "Share video"))
    }

    val openVideo: (Video, List<Video>) -> Unit = { video, queue ->
        val idx = queue.indexOfFirst { it.id == video.id }
        val nextQueue = if (idx >= 0) queue.drop(idx + 1) else queue
        playerViewModel.playVideo(video, queue = nextQueue)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    if (!inPipMode && playerUiState.isPlayerOpen && playerUiState.isMinimized && playerUiState.currentVideo != null) {
                        MiniVideoPlayerBar(
                            video = playerUiState.currentVideo!!,
                            player = playerViewModel.player,
                            isPlaying = playerUiState.isPlaying,
                            positionMsFlow = playerViewModel.positionMs,
                            durationMsFlow = playerViewModel.durationMs,
                            onTogglePlayPause = playerViewModel::togglePlayPause,
                            onExpand = playerViewModel::expand,
                            onClose = playerViewModel::close,
                        )
                    }

                    if (showBottomBar) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.background,
                            tonalElevation = 0.dp,
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (currentRoute != tab.route) {
                                            navController.navigate(tab.route) {
                                                popUpTo(TubeRoute.Home.route) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                        indicatorColor = Color.Transparent,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = TubeRoute.Home.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                composable(TubeRoute.Home.route) {
                    val vm: HomeViewModel = hiltViewModel()
                    HomeScreen(
                        viewModel = vm,
                        onVideoClick = openVideo,
                        onChannelClick = { id -> navController.navigate(TubeRoute.Channel.build(id)) },
                        onWatchLaterClick = { video -> scope.launch { libraryRepository.toggleWatchLater(video) } },
                        onDownloadClick = { video -> downloadManager.startDownload(video, VideoQualityOption.FHD_1080) },
                        onOpenSearch = { navController.navigate(TubeRoute.Search.route) },
                        onOpenSettings = { navController.navigate(TubeRoute.Settings.route) },
                    )
                }

                composable(TubeRoute.Shorts.route) {
                    val vm: ShortsViewModel = hiltViewModel()
                    ShortsScreen(
                        viewModel = vm,
                        streamResolver = streamResolver,
                        isScreenActive = currentRoute == TubeRoute.Shorts.route && !isWatchOverlayVisible && !inPipMode,
                        onOpenAsVideo = { video -> playerViewModel.playVideo(video) },
                        onChannelClick = { id -> navController.navigate(TubeRoute.Channel.build(id)) },
                        onShareVideo = shareVideo,
                    )
                }

                composable(TubeRoute.Subscriptions.route) {
                    val vm: SubscriptionsViewModel = hiltViewModel()
                    SubscriptionsScreen(
                        viewModel = vm,
                        onVideoClick = openVideo,
                        onChannelClick = { id -> navController.navigate(TubeRoute.Channel.build(id)) },
                        onOpenSearch = { navController.navigate(TubeRoute.Search.route) },
                    )
                }

                composable(TubeRoute.Library.route) {
                    val vm: LibraryViewModel = hiltViewModel()
                    LibraryScreen(
                        viewModel = vm,
                        onVideoClick = openVideo,
                        onLocalVideoClick = { uri, title -> playerViewModel.playLocalVideo(uri, title) },
                        onPlaylistClick = { id -> navController.navigate(TubeRoute.Playlist.build(id)) },
                        onOpenSearch = { navController.navigate(TubeRoute.Search.route) },
                        onOpenSettings = { navController.navigate(TubeRoute.Settings.route) },
                    )
                }

                composable(TubeRoute.Search.route) {
                    val vm: SearchViewModel = hiltViewModel()
                    SearchScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onVideoClick = openVideo,
                        onChannelClick = { id -> navController.navigate(TubeRoute.Channel.build(id)) },
                        onPlaylistClick = { id -> navController.navigate(TubeRoute.Playlist.build(id)) },
                    )
                }

                composable(
                    route = TubeRoute.Channel.route,
                    arguments = listOf(navArgument("channelId") { type = NavType.StringType }),
                ) { entry ->
                    val channelId = entry.arguments?.getString("channelId").orEmpty()
                    val vm: ChannelViewModel = hiltViewModel()
                    ChannelScreen(
                        channelId = channelId,
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onVideoClick = openVideo,
                        onPlaylistClick = { id -> navController.navigate(TubeRoute.Playlist.build(id)) },
                    )
                }

                composable(
                    route = TubeRoute.Playlist.route,
                    arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
                ) { entry ->
                    val playlistId = entry.arguments?.getString("playlistId").orEmpty()
                    val vm: PlaylistViewModel = hiltViewModel()
                    PlaylistScreen(
                        playlistId = playlistId,
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onVideoClick = openVideo,
                    )
                }

                composable(TubeRoute.Settings.route) {
                    val vm: SettingsViewModel = hiltViewModel()
                    SettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }

        // Fullscreen / Expanded Watch Overlay (stays mounted smoothly over tabs)
        AnimatedVisibility(
            visible = isWatchOverlayVisible,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.fillMaxSize(),
        ) {
            WatchScreen(
                viewModel = playerViewModel,
                inPipMode = inPipMode,
                onChannelClick = { id -> navController.navigate(TubeRoute.Channel.build(id)) },
                onEnterPip = onEnterPip,
                onShareVideo = shareVideo,
                onPlayerBoundsChanged = onPlayerBoundsChanged,
            )
        }
    }
}
