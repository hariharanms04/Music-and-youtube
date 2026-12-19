package io.github.aedev.raivotube.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import io.github.aedev.raivotube.data.model.ShortVideo
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.data.model.toVideo
import io.github.aedev.raivotube.player.stream.VideoStreamResolver
import io.github.aedev.raivotube.ui.components.ChannelAvatar
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.ui.viewmodel.ShortsViewModel
import io.github.aedev.raivotube.utils.formatViewCount
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
@Composable
fun ShortsScreen(
    viewModel: ShortsViewModel,
    streamResolver: VideoStreamResolver,
    isScreenActive: Boolean,
    onOpenAsVideo: (Video) -> Unit,
    onChannelClick: (String) -> Unit,
    onShareVideo: (String, String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    val shortsPlayer = remember {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                shortsPlayer.pause()
            } else if (event == Lifecycle.Event.ON_RESUME && isScreenActive) {
                shortsPlayer.play()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            shortsPlayer.release()
        }
    }

    LaunchedEffect(isScreenActive) {
        if (!isScreenActive) {
            shortsPlayer.pause()
        } else {
            shortsPlayer.play()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            state.isLoading && state.shorts.isEmpty() -> {
                CircularProgressIndicator(
                    color = YouTubeRed,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            state.error != null && state.shorts.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.error ?: "Couldn't load Shorts", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { viewModel.loadInitial() }) {
                        Text("Retry")
                    }
                }
            }

            state.shorts.isNotEmpty() -> {
                val pagerState = rememberPagerState(pageCount = { state.shorts.size })
                var currentLoadedId by remember { mutableStateOf<String?>(null) }
                var isFirstFrameReady by remember { mutableStateOf(false) }
                var isUserPaused by remember { mutableStateOf(false) }

                DisposableEffect(shortsPlayer) {
                    val listener = object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            isFirstFrameReady = true
                        }
                    }
                    shortsPlayer.addListener(listener)
                    onDispose { shortsPlayer.removeListener(listener) }
                }

                val activeShort = state.shorts.getOrNull(pagerState.currentPage)
                LaunchedEffect(pagerState.currentPage, isScreenActive) {
                    viewModel.onPageSettled(pagerState.currentPage)
                    val target = state.shorts.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                    if (!isScreenActive) return@LaunchedEffect
                    if (currentLoadedId == target.id) {
                        if (!isUserPaused) shortsPlayer.play()
                        return@LaunchedEffect
                    }
                    currentLoadedId = target.id
                    isFirstFrameReady = false
                    isUserPaused = false
                    shortsPlayer.stop()
                    shortsPlayer.clearMediaItems()

                    streamResolver.resolve(target.id).onSuccess { resolved ->
                        if (currentLoadedId != target.id) return@onSuccess
                        val videoStream = resolved.pickVideoStream(1080) ?: return@onSuccess
                        val audioStream = resolved.pickBestAudio()
                        val vDs = DefaultDataSource.Factory(
                            context,
                            OkHttpDataSource.Factory(okHttpClient).setUserAgent(videoStream.userAgent),
                        )
                        val vSource = ProgressiveMediaSource.Factory(vDs)
                            .createMediaSource(MediaItem.fromUri(videoStream.url))
                        val source = if (videoStream.isAdaptiveOnly && audioStream != null) {
                            val aDs = DefaultDataSource.Factory(
                                context,
                                OkHttpDataSource.Factory(okHttpClient).setUserAgent(audioStream.userAgent),
                            )
                            val aSource = ProgressiveMediaSource.Factory(aDs)
                                .createMediaSource(MediaItem.fromUri(audioStream.url))
                            MergingMediaSource(true, true, vSource, aSource)
                        } else {
                            vSource
                        }
                        shortsPlayer.setMediaSource(source)
                        shortsPlayer.prepare()
                        shortsPlayer.playWhenReady = isScreenActive
                    }
                }

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val item = state.shorts[page]
                    val isCurrent = page == pagerState.currentPage

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clickable {
                                if (isCurrent) {
                                    if (shortsPlayer.isPlaying) {
                                        isUserPaused = true
                                        shortsPlayer.pause()
                                    } else {
                                        isUserPaused = false
                                        shortsPlayer.play()
                                    }
                                }
                            },
                    ) {
                        if (isCurrent) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        player = shortsPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== shortsPlayer) view.player = shortsPlayer
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        if (!isCurrent || !isFirstFrameReady) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // Subtle bottom gradient for legibility
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.78f),
                                    )
                                ),
                        )

                        if (isCurrent && isUserPaused) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .align(Alignment.Center)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        ShortOverlayHud(
                            short = item,
                            onChannelClick = { if (item.channelId.isNotBlank()) onChannelClick(item.channelId) },
                            onShare = { onShareVideo(item.id, item.title.ifBlank { "YouTube Short" }) },
                            onOpenFullPlayer = {
                                shortsPlayer.pause()
                                onOpenAsVideo(item.toVideo())
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortOverlayHud(
    short: ShortVideo,
    onChannelClick: () -> Unit,
    onShare: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        // Right action column
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShortActionItem(
                icon = Icons.Filled.ThumbUp,
                label = if (short.likeCount > 0L) formatViewCount(short.likeCount) else "Like",
                onClick = {},
            )
            ShortActionItem(
                icon = Icons.AutoMirrored.Filled.Comment,
                label = if (short.commentCount > 0L) formatViewCount(short.commentCount) else "Comments",
                onClick = onOpenFullPlayer,
            )
            ShortActionItem(
                icon = Icons.Filled.Share,
                label = "Share",
                onClick = onShare,
            )
            ShortActionItem(
                icon = Icons.Filled.OpenInFull,
                label = "Player",
                onClick = onOpenFullPlayer,
            )
        }

        // Bottom left metadata
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(bottom = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onChannelClick),
            ) {
                ChannelAvatar(
                    avatarUrl = short.channelThumbnailUrl,
                    channelName = short.channelName.ifBlank { "Shorts" },
                    size = 34.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = short.channelName.ifBlank { "@creator" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (short.title.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = short.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (short.soundTitle.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = short.soundTitle,
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.36f)),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
