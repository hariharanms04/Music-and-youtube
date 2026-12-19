package io.github.aedev.raivotube.ui.components

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.aedev.raivotube.player.PlayerUiState
import io.github.aedev.raivotube.player.stream.StoryboardFrame
import io.github.aedev.raivotube.player.stream.StoryboardSpec
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.utils.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private sealed interface GestureHudState {
    data class SeekPreview(val targetMs: Long, val deltaSec: Int) : GestureHudState
    data class DoubleTapSeek(val deltaSec: Int) : GestureHudState
    data class ZoomMode(val zoomedToFill: Boolean) : GestureHudState
    data object Speed2x : GestureHudState
}

@OptIn(UnstableApi::class)
@Composable
fun GestureVideoPlayer(
    player: ExoPlayer,
    uiState: PlayerUiState,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    bufferedPositionMsFlow: StateFlow<Long>,
    inPipMode: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onMinimize: () -> Unit,
    onSlideDownOffset: (Float) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleCaptions: () -> Unit,
    onTempSpeed2x: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onPlayerBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionKey by remember { mutableIntStateOf(0) }
    var gestureHud by remember { mutableStateOf<GestureHudState?>(null) }
    var lastTapTimeMs by remember { mutableStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var isZoomedToFill by remember(uiState.currentVideo?.id) { mutableStateOf(false) }
    var isTimelineScrubbing by remember { mutableStateOf(false) }

    // Auto-hide player HUD after 3.5s while playing (never hide while scrubbing timeline)
    LaunchedEffect(controlsVisible, uiState.isPlaying, interactionKey, inPipMode, isTimelineScrubbing) {
        if (!inPipMode && !isTimelineScrubbing && controlsVisible && uiState.isPlaying && !uiState.isBuffering && uiState.error == null) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    val containerModifier = if (uiState.isFullscreen || inPipMode) {
        modifier
            .fillMaxSize()
            .background(Color.Black)
    } else {
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    }

    Box(
        modifier = containerModifier.onGloballyPositioned { coords ->
            val b = coords.boundsInWindow()
            onPlayerBoundsChanged(
                Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
            )
        },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                val desiredResize = if (isZoomedToFill && !inPipMode) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                if (view.resizeMode != desiredResize) {
                    view.resizeMode = desiredResize
                }
                view.keepScreenOn = uiState.isPlaying
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Gesture handling layer (disabled while inside system PiP window)
        if (!inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(uiState.currentVideo?.id, uiState.isFullscreen) {
                        val touchSlop = viewConfig.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val isRightHalf = startX >= width * 0.5f

                            val startPosMs = positionMsFlow.value
                            val totalDurMs = durationMsFlow.value

                            var dragMode = 0 // 0=none, 1=vertical slide-down, 2=horizontal seek, 3=pinch zoom
                            var accumDx = 0f
                            var accumDy = 0f
                            var is2xActive = false
                            var pendingSeekTargetMs: Long? = null
                            var startPinchDist = 0f
                            val downTime = System.currentTimeMillis()

                            val longPressJob = scope.launch {
                                delay(420L)
                                if (dragMode == 0) {
                                    is2xActive = true
                                    onTempSpeed2x(true)
                                    gestureHud = GestureHudState.Speed2x
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                // Two-finger pinch-to-zoom ("Zoomed to fill" / "Original")
                                if (pressed.size >= 2) {
                                    longPressJob.cancel()
                                    if (is2xActive) {
                                        is2xActive = false
                                        onTempSpeed2x(false)
                                    }
                                    onSlideDownOffset(0f)
                                    val p1 = pressed[0].position
                                    val p2 = pressed[1].position
                                    val dist = hypot((p1.x - p2.x).toDouble(), (p1.y - p2.y).toDouble()).toFloat()
                                    if (dragMode != 3 || startPinchDist <= 0f) {
                                        dragMode = 3
                                        startPinchDist = dist.coerceAtLeast(1f)
                                    } else {
                                        val ratio = dist / startPinchDist
                                        if (ratio > 1.12f && !isZoomedToFill) {
                                            isZoomedToFill = true
                                            gestureHud = GestureHudState.ZoomMode(true)
                                            startPinchDist = dist
                                        } else if (ratio < 0.88f && isZoomedToFill) {
                                            isZoomedToFill = false
                                            gestureHud = GestureHudState.ZoomMode(false)
                                            startPinchDist = dist
                                        }
                                    }
                                    pressed.forEach { it.consume() }
                                    continue
                                }

                                if (dragMode == 3) continue

                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break

                                val dx = change.position.x - change.previousPosition.x
                                val dy = change.position.y - change.previousPosition.y
                                accumDx += dx
                                accumDy += dy

                                if (dragMode == 0 && !is2xActive) {
                                    if (abs(accumDx) > touchSlop || abs(accumDy) > touchSlop) {
                                        longPressJob.cancel()
                                        dragMode = if (abs(accumDy) > abs(accumDx)) 1 else 2
                                    }
                                }

                                when (dragMode) {
                                    1 -> {
                                        change.consume()
                                        if (!uiState.isFullscreen) {
                                            // Slide video down smoothly toward in-app Mini Video Player
                                            onSlideDownOffset(accumDy.coerceAtLeast(0f))
                                        }
                                    }

                                    2 -> {
                                        change.consume()
                                        if (totalDurMs > 0L) {
                                            val deltaMs = ((accumDx / width) * 90_000f).toLong()
                                            val target = (startPosMs + deltaMs).coerceIn(0L, totalDurMs)
                                            pendingSeekTargetMs = target
                                            gestureHud = GestureHudState.SeekPreview(
                                                targetMs = target,
                                                deltaSec = ((target - startPosMs) / 1000L).toInt(),
                                            )
                                        }
                                    }
                                }
                            }

                            longPressJob.cancel()

                            if (is2xActive) {
                                onTempSpeed2x(false)
                                gestureHud = null
                            } else if (dragMode == 3) {
                                scope.launch {
                                    delay(950L)
                                    if (gestureHud is GestureHudState.ZoomMode) gestureHud = null
                                }
                            } else if (dragMode == 2 && pendingSeekTargetMs != null) {
                                onSeekTo(pendingSeekTargetMs)
                                gestureHud = null
                            } else if (dragMode == 1) {
                                if (!uiState.isFullscreen && accumDy > 140f) {
                                    onSlideDownOffset(0f)
                                    onMinimize()
                                } else {
                                    onSlideDownOffset(0f)
                                }
                            } else if (System.currentTimeMillis() - downTime < 350L) {
                                val now = System.currentTimeMillis()
                                val isDoubleTap = (now - lastTapTimeMs) < 280L && abs(startX - lastTapX) < width * 0.35f
                                if (isDoubleTap) {
                                    val deltaSec = if (isRightHalf) 10 else -10
                                    onSeekBy(deltaSec * 1000L)
                                    gestureHud = GestureHudState.DoubleTapSeek(deltaSec)
                                    lastTapTimeMs = 0L
                                    scope.launch {
                                        delay(750L)
                                        if (gestureHud is GestureHudState.DoubleTapSeek) gestureHud = null
                                    }
                                } else {
                                    lastTapTimeMs = now
                                    lastTapX = startX
                                    controlsVisible = !controlsVisible
                                    interactionKey++
                                }
                            }
                        }
                    },
            )
        }

        // Loading / Buffering / Error overlay
        if (uiState.isLoadingStream || uiState.isBuffering) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
            )
        }

        if (uiState.error != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = uiState.error,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = onRetry,
                        color = YouTubeRed,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(
                            text = "Retry",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // SponsorBlock auto-skip toast
        AnimatedVisibility(
            visible = uiState.sponsorBanner != null && !inPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = if (controlsVisible) 56.dp else 12.dp),
        ) {
            Surface(
                color = Color(0xFF1F6E43).copy(alpha = 0.92f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = uiState.sponsorBanner.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // Gesture HUD (Seek preview, Double-tap +-10s, 2x Speed)
        gestureHud?.let { hud ->
            GestureOverlayHud(
                hud = hud,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Player Controls HUD
        AnimatedVisibility(
            visible = controlsVisible && !inPipMode && uiState.error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.68f),
                            0.35f to Color.Black.copy(alpha = 0.18f),
                            0.65f to Color.Black.copy(alpha = 0.18f),
                            1f to Color.Black.copy(alpha = 0.78f),
                        )
                    ),
            ) {
                // Top action row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        interactionKey++
                        if (uiState.isFullscreen) onToggleFullscreen() else onMinimize()
                    }) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            tint = Color.White,
                        )
                    }

                    if (uiState.isFullscreen) {
                        Text(
                            text = uiState.currentVideo?.title.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    // Active resolution badge (Auto (1080p) / 2160p 4K) -> tap to switch quality
                    if (uiState.activeResolutionLabel.isNotBlank()) {
                        Surface(
                            onClick = {
                                interactionKey++
                                onOpenSettingsSheet()
                            },
                            color = Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = uiState.activeResolutionLabel,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    if (uiState.captions.isNotEmpty()) {
                        IconButton(onClick = {
                            interactionKey++
                            onToggleCaptions()
                        }) {
                            Icon(
                                imageVector = if (uiState.selectedCaption != null) {
                                    Icons.Filled.ClosedCaption
                                } else {
                                    Icons.Filled.ClosedCaptionOff
                                },
                                contentDescription = "Captions",
                                tint = if (uiState.selectedCaption != null) Color.White else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    if (uiState.isFullscreen) {
                        IconButton(onClick = {
                            interactionKey++
                            isZoomedToFill = !isZoomedToFill
                            gestureHud = GestureHudState.ZoomMode(isZoomedToFill)
                            scope.launch {
                                delay(950L)
                                if (gestureHud is GestureHudState.ZoomMode) gestureHud = null
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Filled.AspectRatio,
                                contentDescription = if (isZoomedToFill) "Original aspect" else "Zoom to fill",
                                tint = if (isZoomedToFill) YouTubeRed else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    IconButton(onClick = {
                        interactionKey++
                        onEnterPip()
                    }) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = "Picture in Picture",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(onClick = {
                        interactionKey++
                        onOpenSettingsSheet()
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Quality & Speed",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Center transport controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            interactionKey++
                            onSeekBy(-10_000L)
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.Black.copy(alpha = 0.35f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Rewind 10s",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    if (!uiState.isLoadingStream && !uiState.isBuffering) {
                        IconButton(
                            onClick = {
                                interactionKey++
                                onTogglePlayPause()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                        ) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.size(56.dp))
                    }

                    IconButton(
                        onClick = {
                            interactionKey++
                            onSeekBy(10_000L)
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.Black.copy(alpha = 0.35f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = "Forward 10s",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                // Bottom seekbar + fullscreen toggle + storyboard frame preview
                PlayerBottomSeekRow(
                    positionMsFlow = positionMsFlow,
                    durationMsFlow = durationMsFlow,
                    bufferedPositionMsFlow = bufferedPositionMsFlow,
                    storyboardSpec = uiState.storyboardSpec,
                    fallbackThumbnailUrl = uiState.currentVideo?.thumbnailUrl.orEmpty(),
                    isLive = uiState.currentVideo?.isLive == true,
                    isFullscreen = uiState.isFullscreen,
                    onScrubbingChanged = { scrubbing ->
                        isTimelineScrubbing = scrubbing
                        if (scrubbing) interactionKey++
                    },
                    onSeekTo = {
                        interactionKey++
                        onSeekTo(it)
                    },
                    onToggleFullscreen = {
                        interactionKey++
                        onToggleFullscreen()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun PlayerBottomSeekRow(
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    bufferedPositionMsFlow: StateFlow<Long>,
    storyboardSpec: StoryboardSpec?,
    fallbackThumbnailUrl: String,
    isLive: Boolean,
    isFullscreen: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val durationMs by durationMsFlow.collectAsStateWithLifecycle()
    val bufferedMs by bufferedPositionMsFlow.collectAsStateWithLifecycle()

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableIntStateOf(1) }

    val dur = durationMs.coerceAtLeast(1L)
    val playedFraction = if (dragging) dragFraction else (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val previewTargetMs = (dragFraction * dur).toLong()
    val displayedSec = ((if (dragging) previewTargetMs else positionMs) / 1000L).toInt()
    val totalSec = (durationMs / 1000L).toInt()

    val density = LocalDensity.current
    val previewWidthDp = 144.dp
    val previewWidthPx = with(density) { previewWidthDp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        // Floating YouTube-style frame preview card above timeline while scrubbing
        if (!isLive && dragging) {
            val rawOffsetX = (dragFraction * barWidthPx) - (previewWidthPx / 2f)
            val clampedOffsetX = rawOffsetX.coerceIn(0f, (barWidthPx - previewWidthPx).coerceAtLeast(0f)).roundToInt()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
            ) {
                TimelineFramePreviewCard(
                    storyboardSpec = storyboardSpec,
                    fallbackThumbnailUrl = fallbackThumbnailUrl,
                    targetMs = previewTargetMs,
                    durationMs = dur,
                    modifier = Modifier
                        .offset { IntOffset(clampedOffsetX, 0) }
                        .width(previewWidthDp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLive) {
                Text(
                    text = "● LIVE",
                    color = YouTubeRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Text(
                    text = "${formatDuration(displayedSec)} / ${formatDuration(totalSec)}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen",
                    tint = Color.White,
                )
            }
        }

        if (!isLive) {
            YouTubeSeekBar(
                playedFraction = playedFraction,
                bufferedFraction = bufferedFraction,
                isDragging = dragging,
                onScrubStart = { frac ->
                    dragging = true
                    dragFraction = frac
                    onScrubbingChanged(true)
                },
                onScrubMove = { frac ->
                    dragFraction = frac
                },
                onScrubEnd = {
                    val target = (dragFraction * dur).toLong()
                    dragging = false
                    onScrubbingChanged(false)
                    onSeekTo(target)
                },
                onBarWidthChanged = { w -> barWidthPx = w.coerceAtLeast(1) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            )
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun YouTubeSeekBar(
    playedFraction: Float,
    bufferedFraction: Float,
    isDragging: Boolean,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onBarWidthChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .onSizeChanged { onBarWidthChanged(it.width) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onScrubStart(frac)
                    onScrubEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onScrubStart(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onScrubMove(frac)
                    },
                    onDragEnd = { onScrubEnd() },
                    onDragCancel = { onScrubEnd() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackHeight = if (isDragging) 5.dp.toPx() else 3.dp.toPx()
            val cy = size.height / 2f
            val topY = cy - trackHeight / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

            // 1. Unbuffered base track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackHeight),
                cornerRadius = corner,
            )

            // 2. Loaded / Buffered portion in crisp white (just like YouTube!)
            val bufW = (bufferedFraction.coerceIn(0f, 1f) * size.width)
            if (bufW > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(0f, topY),
                    size = Size(bufW, trackHeight),
                    cornerRadius = corner,
                )
            }

            // 3. Played portion in YouTube Red
            val playW = (playedFraction.coerceIn(0f, 1f) * size.width)
            if (playW > 0f) {
                drawRoundRect(
                    color = YouTubeRed,
                    topLeft = Offset(0f, topY),
                    size = Size(playW, trackHeight),
                    cornerRadius = corner,
                )
            }

            // 4. Thumb dot
            val thumbRadius = if (isDragging) 8.5.dp.toPx() else 6.dp.toPx()
            drawCircle(
                color = YouTubeRed,
                radius = thumbRadius,
                center = Offset(playW.coerceIn(0f, size.width), cy),
            )
        }
    }
}

@Composable
private fun TimelineFramePreviewCard(
    storyboardSpec: StoryboardSpec?,
    fallbackThumbnailUrl: String,
    targetMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val frame: StoryboardFrame? = remember(storyboardSpec, targetMs, durationMs) {
        storyboardSpec?.frameForTime(targetMs, durationMs)
    }

    var sheetBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadedSheetUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(frame?.sheetUrl) {
        val url = frame?.sheetUrl ?: return@LaunchedEffect
        if (url == loadedSheetUrl && sheetBitmap != null) return@LaunchedEffect
        val req = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .build()
        val res = context.imageLoader.execute(req)
        if (res is SuccessResult) {
            sheetBitmap = res.image.toBitmap()
            loadedSheetUrl = url
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = Color.Black,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.5.dp, Color.White),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            val bmp = sheetBitmap
            if (bmp != null && frame != null && loadedSheetUrl == frame.sheetUrl) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val tileW = (bmp.width / frame.cols).coerceAtLeast(1)
                    val tileH = (bmp.height / frame.rows).coerceAtLeast(1)
                    val srcX = (frame.col * tileW).coerceIn(0, (bmp.width - tileW).coerceAtLeast(0))
                    val srcY = (frame.row * tileH).coerceIn(0, (bmp.height - tileH).coerceAtLeast(0))
                    drawImage(
                        image = bmp.asImageBitmap(),
                        srcOffset = IntOffset(srcX, srcY),
                        srcSize = IntSize(tileW, tileH),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )
                }
            } else if (fallbackThumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = fallbackThumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Surface(
            color = Color.Black.copy(alpha = 0.85f),
            shape = RoundedCornerShape(6.dp),
        ) {
            Text(
                text = formatDuration((targetMs / 1000L).toInt()),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun GestureOverlayHud(
    hud: GestureHudState,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        when (hud) {
            is GestureHudState.SeekPreview -> {
                val sign = if (hud.deltaSec >= 0) "+" else ""
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = formatDuration((hud.targetMs / 1000L).toInt()),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = "$sign${hud.deltaSec}s",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                    )
                }
            }

            is GestureHudState.DoubleTapSeek -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (hud.deltaSec >= 0) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (hud.deltaSec >= 0) "+${hud.deltaSec}s" else "${hud.deltaSec}s",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            GestureHudState.Speed2x -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "2x Speed",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }

            is GestureHudState.ZoomMode -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AspectRatio,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hud.zoomedToFill) "Zoomed to fill" else "Original",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
