package io.github.aedev.flowmusic.ui.components

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import io.github.aedev.flowmusic.data.local.UserPlaylistUi
import io.github.aedev.flowmusic.data.lyrics.LyricsResult
import io.github.aedev.flowmusic.data.model.MusicTrack
import kotlinx.coroutines.flow.StateFlow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerSheet(
    track: MusicTrack,
    queue: List<MusicTrack>,
    currentIndex: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    playbackSpeed: Float,
    playingFrom: String,
    playbackError: String?,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    dynamicThemeEnabled: Boolean,
    lyrics: LyricsResult?,
    isLyricsLoading: Boolean,
    lyricsOffsetMs: Long,
    sleepTimerRemainingMs: Long?,
    sleepAfterCurrentTrack: Boolean,
    userPlaylists: List<UserPlaylistUi>,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onSkipToIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRefreshLyrics: () -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onSleepAtEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onCreatePlaylistAndAdd: (String) -> Unit,
    onGoToArtist: (String) -> Unit,
    onGoToAlbum: (String) -> Unit,
) {
    var showLyrics by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showTrackOptions by remember { mutableStateOf(false) }
    var dismissDragOffset by remember { mutableFloatStateOf(0f) }

    val palette = rememberMediaPalette(track.highResThumbnailUrl)
    val playerScheme = rememberPlayerColorScheme(palette, dynamicThemeEnabled)

    BackHandler {
        if (showLyrics) {
            showLyrics = false
        } else {
            onDismiss()
        }
    }

    MaterialTheme(colorScheme = playerScheme) {
        val scheme = MaterialTheme.colorScheme
        val backdropBrush = remember(scheme.surface) {
            Brush.verticalGradient(
                colors = listOf(
                    scheme.surface,
                    scheme.surfaceContainerLowest,
                    Color.Black,
                ),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dismissDragOffset > 140f && !showLyrics) {
                                onDismiss()
                            }
                            dismissDragOffset = 0f
                        },
                        onDragCancel = { dismissDragOffset = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0) dismissDragOffset += dragAmount
                        },
                    )
                },
        ) {
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "playerLyricsSwitch",
            ) { lyricsVisible ->
                if (lyricsVisible) {
                    LyricsPlayerView(
                        track = track,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        positionMsFlow = positionMsFlow,
                        lyrics = lyrics,
                        isLoading = isLyricsLoading,
                        lyricsOffsetMs = lyricsOffsetMs,
                        onBack = { showLyrics = false },
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekTo = onSeekTo,
                        onRefresh = onRefreshLyrics,
                        onAdjustOffset = onAdjustLyricsOffset,
                        onMoreClick = { showMoreSheet = true },
                    )
                } else {
                    MainNowPlayingView(
                        track = track,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        positionMsFlow = positionMsFlow,
                        durationMsFlow = durationMsFlow,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        playingFrom = playingFrom,
                        playbackError = playbackError,
                        isLiked = isLiked,
                        isDownloaded = isDownloaded,
                        downloadProgress = downloadProgress,
                        sleepTimerActive = sleepTimerRemainingMs != null || sleepAfterCurrentTrack,
                        onDismiss = onDismiss,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleLike = onToggleLike,
                        onDownload = onDownload,
                        onRemoveDownload = onRemoveDownload,
                        onOpenLyrics = { showLyrics = true },
                        onOpenQueue = { showQueueSheet = true },
                        onOpenMore = { showMoreSheet = true },
                        onArtistClick = {
                            val artistId = track.artists.firstOrNull()?.id ?: track.channelId.takeIf { it.isNotBlank() }
                            if (artistId != null) {
                                onDismiss()
                                onGoToArtist(artistId)
                            }
                        },
                    )
                }
            }
        }

        if (showQueueSheet) {
            QueueBottomSheet(
                queue = queue,
                currentIndex = currentIndex,
                playingFrom = playingFrom,
                onDismiss = { showQueueSheet = false },
                onTrackClick = onSkipToIndex,
                onRemove = onRemoveFromQueue,
                onMove = onMoveQueueItem,
            )
        }

        if (showMoreSheet) {
            val context = LocalContext.current
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                containerColor = scheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    MoreSheetRow(
                        icon = Icons.Rounded.Timer,
                        label = when {
                            sleepAfterCurrentTrack -> "Sleep timer • End of track"
                            sleepTimerRemainingMs != null -> "Sleep timer • ${formatDurationMs(sleepTimerRemainingMs)}"
                            else -> "Sleep timer"
                        },
                        onClick = {
                            showMoreSheet = false
                            showSleepTimerDialog = true
                        },
                    )
                    MoreSheetRow(
                        icon = Icons.Rounded.Speed,
                        label = "Playback speed (${playbackSpeed}x)",
                        onClick = {
                            showMoreSheet = false
                            showSpeedDialog = true
                        },
                    )
                    MoreSheetRow(
                        icon = Icons.Rounded.Equalizer,
                        label = "System Equalizer",
                        onClick = {
                            showMoreSheet = false
                            runCatching {
                                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                                }
                                context.startActivity(intent)
                            }
                        },
                    )
                    MoreSheetRow(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = "Track options & playlists",
                        onClick = {
                            showMoreSheet = false
                            showTrackOptions = true
                        },
                    )
                    val artistId = track.artists.firstOrNull()?.id ?: track.channelId.takeIf { it.isNotBlank() }
                    if (artistId != null) {
                        MoreSheetRow(
                            icon = Icons.Rounded.Person,
                            label = "Go to artist",
                            onClick = {
                                showMoreSheet = false
                                onDismiss()
                                onGoToArtist(artistId)
                            },
                        )
                    }
                    val albumId = track.albumId
                    if (!albumId.isNullOrBlank()) {
                        MoreSheetRow(
                            icon = Icons.Rounded.Album,
                            label = "Go to album",
                            onClick = {
                                showMoreSheet = false
                                onDismiss()
                                onGoToAlbum(albumId)
                            },
                        )
                    }
                }
            }
        }

        if (showTrackOptions) {
            TrackOptionsSheet(
                track = track,
                isLiked = isLiked,
                isDownloaded = isDownloaded,
                userPlaylists = userPlaylists,
                onDismiss = { showTrackOptions = false },
                onPlayNext = {},
                onAddToQueue = {},
                onToggleLike = onToggleLike,
                onDownload = onDownload,
                onRemoveDownload = onRemoveDownload,
                onAddToPlaylist = onAddToPlaylist,
                onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
                onGoToArtist = {
                    onDismiss()
                    onGoToArtist(it)
                },
                onGoToAlbum = {
                    onDismiss()
                    onGoToAlbum(it)
                },
            )
        }

        if (showSleepTimerDialog) {
            AlertDialog(
                onDismissRequest = { showSleepTimerDialog = false },
                title = { Text("Sleep timer") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 30, 45, 60).forEach { mins ->
                            TextButton(
                                onClick = {
                                    onStartSleepTimer(mins)
                                    showSleepTimerDialog = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("$mins minutes", modifier = Modifier.fillMaxWidth())
                            }
                        }
                        TextButton(
                            onClick = {
                                onSleepAtEndOfTrack()
                                showSleepTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("End of current track", modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {
                    if (sleepTimerRemainingMs != null || sleepAfterCurrentTrack) {
                        TextButton(
                            onClick = {
                                onCancelSleepTimer()
                                showSleepTimerDialog = false
                            },
                        ) {
                            Text("Turn off")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSleepTimerDialog = false }) {
                        Text("Close")
                    }
                },
            )
        }

        if (showSpeedDialog) {
            AlertDialog(
                onDismissRequest = { showSpeedDialog = false },
                title = { Text("Playback speed") },
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
                            FilterChip(
                                selected = playbackSpeed == speed,
                                onClick = {
                                    onSetPlaybackSpeed(speed)
                                    showSpeedDialog = false
                                },
                                label = { Text("${speed}x") },
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSpeedDialog = false }) {
                        Text("Done")
                    }
                },
            )
        }
    }
}

@Composable
private fun MainNowPlayingView(
    track: MusicTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    playingFrom: String,
    playbackError: String?,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    sleepTimerActive: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onArtistClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var swipeDrag by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.onSurface.copy(alpha = 0.8f),
                )
                val subtitle = playingFrom.ifBlank {
                    if (track.isLocal) "Local Audio" else "YouTube Music"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenMore) {
                Icon(
                    imageVector = if (sleepTimerActive) Icons.Rounded.Timer else Icons.Rounded.MoreVert,
                    contentDescription = "More",
                    tint = if (sleepTimerActive) scheme.primary else scheme.onSurface,
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.5f))

        ArtworkImage(
            url = track.highResThumbnailUrl,
            contentDescription = track.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .pointerInput(track.videoId) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeDrag < -90f) onNext()
                            else if (swipeDrag > 90f) onPrevious()
                            swipeDrag = 0f
                        },
                        onDragCancel = { swipeDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> swipeDrag += dragAmount },
                    )
                },
            shape = RoundedCornerShape(22.dp),
            iconSize = 64.dp,
        )

        Spacer(modifier = Modifier.weight(0.6f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onArtistClick),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (!track.isLocal) {
                Surface(
                    onClick = { if (isDownloaded) onRemoveDownload() else onDownload() },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDownloaded) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (downloadProgress != null) {
                            CircularProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = scheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = "Download",
                                tint = if (isDownloaded) scheme.primary else scheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Surface(
                onClick = onToggleLike,
                shape = RoundedCornerShape(12.dp),
                color = if (isLiked) scheme.primaryContainer else scheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) scheme.primary else scheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        if (playbackError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = playbackError,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        PlayerSeekSection(
            positionMsFlow = positionMsFlow,
            durationMsFlow = durationMsFlow,
            onSeekTo = onSeekTo,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onPrevious,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.size(62.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(18.dp))

            Surface(
                onClick = onTogglePlayPause,
                shape = RoundedCornerShape(26.dp),
                color = scheme.primary,
                modifier = Modifier.size(width = 138.dp, height = 68.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = scheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(18.dp))

            Surface(
                onClick = onNext,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.size(62.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UtilityTileButton(
                icon = Icons.Rounded.Lyrics,
                contentDescription = "Lyrics",
                active = false,
                onClick = onOpenLyrics,
                modifier = Modifier.weight(1f),
            )
            UtilityTileButton(
                icon = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                active = shuffleEnabled,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f),
            )
            UtilityTileButton(
                icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat",
                active = repeatMode != Player.REPEAT_MODE_OFF,
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
            UtilityTileButton(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = "Queue",
                active = false,
                onClick = onOpenQueue,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onOpenMore,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun PlayerSeekSection(
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val positionMs by positionMsFlow.collectAsState()
    val durationMs by durationMsFlow.collectAsState()
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    val effectiveDuration = durationMs.coerceAtLeast(1L)
    val sliderPos = if (isScrubbing) scrubPositionMs else positionMs.toFloat().coerceIn(0f, effectiveDuration.toFloat())

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = sliderPos,
            onValueChange = {
                isScrubbing = true
                scrubPositionMs = it
            },
            onValueChangeFinished = {
                onSeekTo(scrubPositionMs.toLong())
                isScrubbing = false
            },
            valueRange = 0f..effectiveDuration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.surfaceContainerHighest,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDurationMs(sliderPos.toLong()),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = formatDurationMs(durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UtilityTileButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
        modifier = modifier.height(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) scheme.primary else scheme.onSurface,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun LyricsPlayerView(
    track: MusicTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMsFlow: StateFlow<Long>,
    lyrics: LyricsResult?,
    isLoading: Boolean,
    lyricsOffsetMs: Long,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRefresh: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onMoreClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val positionMs by positionMsFlow.collectAsState()
    val effectivePos = positionMs + lyricsOffsetMs

    val activeIndex = remember(lyrics, effectivePos) {
        if (lyrics == null || !lyrics.isSynced || lyrics.entries.isEmpty()) -1
        else {
            var idx = -1
            for (i in lyrics.entries.indices) {
                if (lyrics.entries[i].timeMs <= effectivePos) idx = i else break
            }
            idx
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lyrics?.isSynced == true) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.86f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(
                    url = track.listThumbnailUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = scheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Finding synced lyrics...", color = scheme.onSurfaceVariant)
                    }
                }
                lyrics == null || lyrics.entries.isEmpty() -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No lyrics available for this track",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(lyrics.entries) { idx, entry ->
                            val isCurrent = lyrics.isSynced && idx == activeIndex
                            val scale by animateFloatAsState(
                                targetValue = if (isCurrent) 1.04f else 0.96f,
                                label = "lyricScale",
                            )
                            val alpha by animateFloatAsState(
                                targetValue = when {
                                    !lyrics.isSynced -> 0.88f
                                    isCurrent -> 1f
                                    else -> 0.36f
                                },
                                label = "lyricAlpha",
                            )
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 26.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                ),
                                color = if (isCurrent) scheme.primary else scheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .alpha(alpha)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = lyrics.isSynced) {
                                        onSeekTo((entry.timeMs - lyricsOffsetMs).coerceAtLeast(0L))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        if (lyrics != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${lyrics.source} • Offset ${lyricsOffsetMs / 1000.0}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                if (lyrics.isSynced) {
                    TextButton(onClick = { onAdjustOffset(-500L) }) { Text("-0.5s") }
                    TextButton(onClick = { onAdjustOffset(500L) }) { Text("+0.5s") }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to artwork",
                        tint = scheme.onSurface,
                    )
                }
            }

            Surface(
                onClick = onTogglePlayPause,
                shape = RoundedCornerShape(18.dp),
                color = scheme.primary,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = scheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }

            Surface(
                onClick = onMoreClick,
                shape = CircleShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueBottomSheet(
    queue: List<MusicTrack>,
    currentIndex: Int,
    playingFrom: String,
    onDismiss: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val lazyListState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(lazyListState) { from, to ->
        onMove(from.index, to.index)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "Playing Queue",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
            if (playingFrom.isNotBlank()) {
                Text(
                    text = "Playing from $playingFrom",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                state = lazyListState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(queue, key = { idx, item -> "${item.videoId}_$idx" }) { idx, item ->
                    ReorderableItem(reorderState, key = "${item.videoId}_$idx") { isDragging ->
                        val active = idx == currentIndex
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isDragging -> scheme.surfaceContainerHighest
                                active -> scheme.primaryContainer.copy(alpha = 0.45f)
                                else -> Color.Transparent
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTrackClick(idx) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Drag to reorder",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .draggableHandle()
                                        .padding(end = 10.dp),
                                )
                                ArtworkImage(
                                    url = item.listThumbnailUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (active) scheme.primary else scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (!active) {
                                    IconButton(onClick = { onRemove(idx) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove from queue",
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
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

@Composable
private fun MoreSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
