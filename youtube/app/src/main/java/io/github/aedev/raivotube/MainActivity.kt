package io.github.aedev.raivotube

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.aedev.raivotube.data.download.VideoDownloadManager
import io.github.aedev.raivotube.data.local.RaivoTubePreferences
import io.github.aedev.raivotube.data.local.ThemeMode
import io.github.aedev.raivotube.data.local.VideoLibraryRepository
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.player.PictureInPictureHelper
import io.github.aedev.raivotube.player.VideoPlayerController
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import io.github.aedev.raivotube.ui.navigation.RaivoTubeApp
import io.github.aedev.raivotube.ui.theme.RaivoTubeTheme
import io.github.aedev.raivotube.ui.viewmodel.PlayerViewModel
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerController: VideoPlayerController
    @Inject lateinit var preferences: RaivoTubePreferences
    @Inject lateinit var libraryRepository: VideoLibraryRepository
    @Inject lateinit var downloadManager: VideoDownloadManager
    @Inject lateinit var streamResolver: VideoStreamResolver

    private val playerViewModel: PlayerViewModel by viewModels()

    private var inPipModeState by mutableStateOf(false)
    private var pendingChannelRoute by mutableStateOf<String?>(null)
    private var latestPlayerBounds: Rect? = null
    private var autoPipEnabledLatest: Boolean = true

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PictureInPictureHelper.ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(PictureInPictureHelper.EXTRA_CONTROL_TYPE, 0)) {
                PictureInPictureHelper.CONTROL_TYPE_PLAY_PAUSE -> playerController.togglePlayPause()
                PictureInPictureHelper.CONTROL_TYPE_REWIND -> playerController.seekBy(-10_000L)
                PictureInPictureHelper.CONTROL_TYPE_FORWARD -> playerController.seekBy(10_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(PictureInPictureHelper.ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIntent(intent)

        setContent {
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)
            val autoPip by preferences.autoPipEnabled.collectAsStateWithLifecycle(initialValue = true)
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(autoPip, playerState.isPlaying, playerState.isPlayerOpen) {
                autoPipEnabledLatest = autoPip
                if (playerState.isPlayerOpen) {
                    PictureInPictureHelper.updateParams(
                        activity = this@MainActivity,
                        isPlaying = playerState.isPlaying,
                        autoEnter = autoPip,
                        sourceRectHint = latestPlayerBounds,
                    )
                }
            }

            RaivoTubeTheme(themeMode = themeMode) {
                RaivoTubeApp(
                    playerViewModel = playerViewModel,
                    streamResolver = streamResolver,
                    libraryRepository = libraryRepository,
                    downloadManager = downloadManager,
                    inPipMode = inPipModeState,
                    pendingChannelRoute = pendingChannelRoute,
                    onConsumeChannelRoute = { pendingChannelRoute = null },
                    onEnterPip = { enterPipNow() },
                    onPlayerBoundsChanged = { rect ->
                        if (latestPlayerBounds != rect) {
                            latestPlayerBounds = rect
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playerViewModel.uiState.value
        if (autoPipEnabledLatest && state.isPlayerOpen && state.isPlaying && !inPipModeState) {
            enterPipNow()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipModeState = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            playerController.expandPlayer()
        }
    }

    override fun onStop() {
        super.onStop()
        playerController.onActivityBackgrounded(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    private fun enterPipNow() {
        val state = playerViewModel.uiState.value
        if (!state.isPlayerOpen) return
        if (state.isMinimized) playerController.expandPlayer()
        PictureInPictureHelper.enterPip(
            activity = this,
            isPlaying = state.isPlaying,
            sourceRectHint = latestPlayerBounds,
        )
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri: Uri = intent?.data ?: return
        val host = uri.host?.lowercase().orEmpty()
        val videoId: String? = when {
            host == "youtu.be" -> uri.pathSegments.firstOrNull()
            uri.path?.startsWith("/shorts/") == true -> uri.pathSegments.getOrNull(1)
            uri.path?.startsWith("/embed/") == true -> uri.pathSegments.getOrNull(1)
            uri.path?.startsWith("/live/") == true -> uri.pathSegments.getOrNull(1)
            else -> uri.getQueryParameter("v")
        }?.takeIf { it.isNotBlank() }

        if (videoId != null) {
            val startSec = uri.getQueryParameter("t")?.filter { it.isDigit() }?.toLongOrNull()
            playerViewModel.playVideo(
                video = Video(
                    id = videoId,
                    title = "Loading video...",
                    channelName = "",
                    channelId = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hq720.jpg",
                    duration = 0,
                    viewCount = 0L,
                    uploadDate = "",
                ),
                startPositionMs = startSec?.times(1000L),
            )
            return
        }

        val path = uri.path.orEmpty()
        if (path.startsWith("/channel/") || path.startsWith("/@")) {
            val ch = if (path.startsWith("/channel/")) uri.pathSegments.getOrNull(1) else path.trimStart('/')
            if (!ch.isNullOrBlank()) {
                pendingChannelRoute = ch
            }
        }
    }
}
