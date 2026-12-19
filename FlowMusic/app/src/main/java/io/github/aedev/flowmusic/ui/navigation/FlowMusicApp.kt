package io.github.aedev.flowmusic.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.FullPlayerSheet
import io.github.aedev.flowmusic.ui.components.MiniPlayerBar
import io.github.aedev.flowmusic.ui.components.TrackOptionsSheet
import io.github.aedev.flowmusic.ui.screens.ArtistScreen
import io.github.aedev.flowmusic.ui.screens.BrowseScreen
import io.github.aedev.flowmusic.ui.screens.CollectionScreen
import io.github.aedev.flowmusic.ui.screens.HomeScreen
import io.github.aedev.flowmusic.ui.screens.LibraryScreen
import io.github.aedev.flowmusic.ui.screens.SearchScreen
import io.github.aedev.flowmusic.ui.screens.SettingsScreen
import io.github.aedev.flowmusic.ui.viewmodel.ArtistViewModel
import io.github.aedev.flowmusic.ui.viewmodel.BrowseViewModel
import io.github.aedev.flowmusic.ui.viewmodel.CollectionViewModel
import io.github.aedev.flowmusic.ui.viewmodel.HomeViewModel
import io.github.aedev.flowmusic.ui.viewmodel.LibraryViewModel
import io.github.aedev.flowmusic.ui.viewmodel.PlayerViewModel
import io.github.aedev.flowmusic.ui.viewmodel.SearchViewModel
import io.github.aedev.flowmusic.ui.viewmodel.SettingsViewModel

private data class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val TopTabs = listOf(
    TopTab("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    TopTab("search", "Search", Icons.Rounded.Search, Icons.Outlined.Search),
    TopTab("library", "Your Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
)

@Composable
fun FlowMusicApp(
    deepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {},
    playerViewModel: PlayerViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val currentTrack by playerViewModel.player.currentTrack.collectAsState()
    val queue by playerViewModel.player.queue.collectAsState()
    val currentIndex by playerViewModel.player.currentIndex.collectAsState()
    val isPlaying by playerViewModel.player.isPlaying.collectAsState()
    val isBuffering by playerViewModel.player.isBuffering.collectAsState()
    val shuffleEnabled by playerViewModel.player.shuffleEnabled.collectAsState()
    val repeatMode by playerViewModel.player.repeatMode.collectAsState()
    val playbackSpeed by playerViewModel.player.playbackSpeed.collectAsState()
    val playingFrom by playerViewModel.player.playingFrom.collectAsState()
    val playbackError by playerViewModel.player.playbackError.collectAsState()
    val lyrics by playerViewModel.player.lyrics.collectAsState()
    val isLyricsLoading by playerViewModel.player.isLyricsLoading.collectAsState()
    val sleepRemaining by playerViewModel.player.sleepTimerRemainingMs.collectAsState()
    val sleepAfterTrack by playerViewModel.player.sleepAfterCurrentTrack.collectAsState()

    val isCurrentLiked by playerViewModel.isCurrentTrackLiked.collectAsState()
    val likedIds by playerViewModel.likedIds.collectAsState()
    val downloadedIds by playerViewModel.downloadedIds.collectAsState()
    val downloadProgress by playerViewModel.downloadProgress.collectAsState()
    val userPlaylists by playerViewModel.userPlaylists.collectAsState()
    val dynamicPlayerTheme by playerViewModel.dynamicPlayerTheme.collectAsState()
    val lyricsOffsetMs by playerViewModel.lyricsOffsetMs.collectAsState()

    val focusManager = LocalFocusManager.current
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }

    val openPlaylist: (MusicPlaylist) -> Unit = { pl ->
        val type = if (pl.isAlbum) "album" else "playlist"
        navController.navigate("collection/$type/${Uri.encode(pl.id)}")
    }
    val openArtist: (String) -> Unit = { channelId ->
        navController.navigate("artist/${Uri.encode(channelId)}")
    }

    LaunchedEffect(deepLinkUri) {
        val uri = deepLinkUri ?: return@LaunchedEffect
        val videoId = uri.getQueryParameter("v")
        val listId = uri.getQueryParameter("list")
        val path = uri.path.orEmpty()
        when {
            !videoId.isNullOrBlank() -> {
                val track = MusicTrack(
                    videoId = videoId,
                    title = "Loading track...",
                    artist = "YouTube Music",
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    duration = 0,
                )
                playerViewModel.player.playTrack(track)
                isPlayerExpanded = true
            }
            !listId.isNullOrBlank() -> {
                navController.navigate("collection/playlist/${Uri.encode(listId)}")
            }
            path.startsWith("/channel/") -> {
                val channelId = path.removePrefix("/channel/").substringBefore('/')
                if (channelId.isNotBlank()) openArtist(channelId)
            }
        }
        onDeepLinkConsumed()
    }

    val miniBarPadding = if (currentTrack != null) 72.dp else 0.dp

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    currentTrack?.let { activeTrack ->
                        MiniPlayerBar(
                            track = activeTrack,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            isLiked = isCurrentLiked,
                            positionMsFlow = playerViewModel.player.positionMs,
                            durationMsFlow = playerViewModel.player.durationMs,
                            onExpand = {
                                focusManager.clearFocus()
                                isPlayerExpanded = true
                            },
                            onTogglePlayPause = playerViewModel.player::togglePlayPause,
                            onToggleLike = { playerViewModel.toggleLike(activeTrack) },
                            onNext = playerViewModel.player::next,
                            onPrevious = playerViewModel.player::previous,
                        )
                    }

                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = "home",
                ) {
                    composable("home") {
                        val vm: HomeViewModel = hiltViewModel()
                        HomeScreen(
                            viewModel = vm,
                            currentTrackId = currentTrack?.videoId,
                            downloadedIds = downloadedIds,
                            bottomContentPadding = miniBarPadding,
                            onTrackClick = { track, q, source ->
                                playerViewModel.player.playTrack(track, q, source)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onPlaylistClick = openPlaylist,
                            onArtistClick = openArtist,
                            onMoodClick = { mood ->
                                val encodedTitle = Uri.encode(mood.title)
                                val encodedBrowse = Uri.encode(mood.browseId)
                                val encodedParams = Uri.encode(mood.params.orEmpty())
                                navController.navigate("browse/$encodedTitle/$encodedBrowse?params=$encodedParams")
                            },
                            onSettingsClick = { navController.navigate("settings") },
                        )
                    }

                    composable("search") {
                        val vm: SearchViewModel = hiltViewModel()
                        SearchScreen(
                            viewModel = vm,
                            currentTrackId = currentTrack?.videoId,
                            downloadedIds = downloadedIds,
                            bottomContentPadding = miniBarPadding,
                            onTrackClick = { track, q, source ->
                                playerViewModel.player.playTrack(track, q, source)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onPlaylistClick = openPlaylist,
                            onArtistClick = openArtist,
                            onMoodClick = { mood ->
                                val encodedTitle = Uri.encode(mood.title)
                                val encodedBrowse = Uri.encode(mood.browseId)
                                val encodedParams = Uri.encode(mood.params.orEmpty())
                                navController.navigate("browse/$encodedTitle/$encodedBrowse?params=$encodedParams")
                            },
                        )
                    }

                    composable("library") {
                        val vm: LibraryViewModel = hiltViewModel()
                        LibraryScreen(
                            viewModel = vm,
                            bottomContentPadding = miniBarPadding,
                            onOpenCollection = { type, id ->
                                navController.navigate("collection/$type/${Uri.encode(id)}")
                            },
                        )
                    }

                    composable(
                        route = "collection/{type}/{id}",
                        arguments = listOf(
                            navArgument("type") { type = NavType.StringType },
                            navArgument("id") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        val type = entry.arguments?.getString("type").orEmpty()
                        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
                        val vm: CollectionViewModel = hiltViewModel()
                        CollectionScreen(
                            type = type,
                            id = id,
                            viewModel = vm,
                            currentTrackId = currentTrack?.videoId,
                            downloadedIds = downloadedIds,
                            bottomContentPadding = miniBarPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { tracks, idx, shuffle, source ->
                                playerViewModel.player.playQueue(tracks, idx, shuffle, source)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onDownloadAll = { tracks ->
                                tracks.forEach { playerViewModel.downloadTrack(it) }
                            },
                            onArtistClick = openArtist,
                        )
                    }

                    composable(
                        route = "artist/{channelId}",
                        arguments = listOf(navArgument("channelId") { type = NavType.StringType }),
                    ) { entry ->
                        val channelId = Uri.decode(entry.arguments?.getString("channelId").orEmpty())
                        val vm: ArtistViewModel = hiltViewModel()
                        ArtistScreen(
                            channelId = channelId,
                            viewModel = vm,
                            currentTrackId = currentTrack?.videoId,
                            downloadedIds = downloadedIds,
                            bottomContentPadding = miniBarPadding,
                            onBack = { navController.popBackStack() },
                            onPlayQueue = { tracks, idx, shuffle, source ->
                                playerViewModel.player.playQueue(tracks, idx, shuffle, source)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onOpenAlbum = { albumId ->
                                navController.navigate("collection/album/${Uri.encode(albumId)}")
                            },
                            onOpenPlaylist = openPlaylist,
                            onArtistClick = openArtist,
                        )
                    }

                    composable(
                        route = "browse/{title}/{browseId}?params={params}",
                        arguments = listOf(
                            navArgument("title") { type = NavType.StringType },
                            navArgument("browseId") { type = NavType.StringType },
                            navArgument("params") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { entry ->
                        val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                        val browseId = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                        val params = Uri.decode(entry.arguments?.getString("params").orEmpty()).takeIf { it.isNotBlank() }
                        val vm: BrowseViewModel = hiltViewModel()
                        BrowseScreen(
                            title = title,
                            browseId = browseId,
                            params = params,
                            viewModel = vm,
                            currentTrackId = currentTrack?.videoId,
                            downloadedIds = downloadedIds,
                            bottomContentPadding = miniBarPadding,
                            onBack = { navController.popBackStack() },
                            onTrackClick = { track, q, source ->
                                playerViewModel.player.playTrack(track, q, source)
                            },
                            onTrackMoreClick = { menuTrack = it },
                            onPlaylistClick = openPlaylist,
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            bottomContentPadding = miniBarPadding,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }

        // Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = isPlayerExpanded && currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            currentTrack?.let { activeTrack ->
                FullPlayerSheet(
                    track = activeTrack,
                    queue = queue,
                    currentIndex = currentIndex,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    positionMsFlow = playerViewModel.player.positionMs,
                    durationMsFlow = playerViewModel.player.durationMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    playbackSpeed = playbackSpeed,
                    playingFrom = playingFrom,
                    playbackError = playbackError,
                    isLiked = isCurrentLiked,
                    isDownloaded = activeTrack.videoId in downloadedIds,
                    downloadProgress = downloadProgress[activeTrack.videoId],
                    dynamicThemeEnabled = dynamicPlayerTheme,
                    lyrics = lyrics,
                    isLyricsLoading = isLyricsLoading,
                    lyricsOffsetMs = lyricsOffsetMs,
                    sleepTimerRemainingMs = sleepRemaining,
                    sleepAfterCurrentTrack = sleepAfterTrack,
                    userPlaylists = userPlaylists,
                    onDismiss = { isPlayerExpanded = false },
                    onTogglePlayPause = playerViewModel.player::togglePlayPause,
                    onNext = playerViewModel.player::next,
                    onPrevious = playerViewModel.player::previous,
                    onSeekTo = playerViewModel.player::seekTo,
                    onToggleShuffle = playerViewModel.player::toggleShuffle,
                    onCycleRepeat = playerViewModel.player::cycleRepeat,
                    onToggleLike = { playerViewModel.toggleLike(activeTrack) },
                    onDownload = { playerViewModel.downloadTrack(activeTrack) },
                    onRemoveDownload = { playerViewModel.removeDownload(activeTrack.videoId) },
                    onSkipToIndex = playerViewModel.player::skipToIndex,
                    onRemoveFromQueue = playerViewModel.player::removeFromQueue,
                    onMoveQueueItem = playerViewModel.player::moveQueueItem,
                    onRefreshLyrics = playerViewModel.player::refreshLyrics,
                    onAdjustLyricsOffset = playerViewModel::adjustLyricsOffset,
                    onSetPlaybackSpeed = playerViewModel.player::setPlaybackSpeed,
                    onStartSleepTimer = playerViewModel.player::startSleepTimer,
                    onSleepAtEndOfTrack = playerViewModel.player::sleepAtEndOfTrack,
                    onCancelSleepTimer = playerViewModel.player::cancelSleepTimer,
                    onAddToPlaylist = { plId -> playerViewModel.addToPlaylist(plId, activeTrack) },
                    onCreatePlaylistAndAdd = { name -> playerViewModel.createPlaylistAndAdd(name, activeTrack) },
                    onGoToArtist = openArtist,
                    onGoToAlbum = { albumId ->
                        navController.navigate("collection/album/${Uri.encode(albumId)}")
                    },
                )
            }
        }

        menuTrack?.let { selected ->
            TrackOptionsSheet(
                track = selected,
                isLiked = selected.videoId in likedIds,
                isDownloaded = selected.videoId in downloadedIds,
                userPlaylists = userPlaylists,
                onDismiss = { menuTrack = null },
                onPlayNext = { playerViewModel.player.playNext(selected) },
                onAddToQueue = { playerViewModel.player.addToQueue(selected) },
                onToggleLike = { playerViewModel.toggleLike(selected) },
                onDownload = { playerViewModel.downloadTrack(selected) },
                onRemoveDownload = { playerViewModel.removeDownload(selected.videoId) },
                onAddToPlaylist = { plId -> playerViewModel.addToPlaylist(plId, selected) },
                onCreatePlaylistAndAdd = { name -> playerViewModel.createPlaylistAndAdd(name, selected) },
                onGoToArtist = openArtist,
                onGoToAlbum = { albumId ->
                    navController.navigate("collection/album/${Uri.encode(albumId)}")
                },
            )
        }
    }
}
