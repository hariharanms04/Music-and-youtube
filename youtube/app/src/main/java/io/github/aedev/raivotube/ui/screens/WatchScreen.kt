package io.github.aedev.raivotube.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.raivotube.data.model.Comment
import io.github.aedev.raivotube.data.model.RichTextTarget
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import io.github.aedev.raivotube.ui.components.ChannelAvatar
import io.github.aedev.raivotube.ui.components.CompactVideoRow
import io.github.aedev.raivotube.ui.components.GestureVideoPlayer
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.ui.viewmodel.PlayerViewModel
import io.github.aedev.raivotube.utils.formatViewCount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchScreen(
    viewModel: PlayerViewModel,
    inPipMode: Boolean,
    onChannelClick: (String) -> Unit,
    onEnterPip: () -> Unit,
    onShareVideo: (String, String) -> Unit,
    onPlayerBoundsChanged: (Rect) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val localState by viewModel.currentVideoLocalState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isSubscribedToCurrentChannel.collectAsStateWithLifecycle()
    val metadata by viewModel.watchMetadata.collectAsStateWithLifecycle()
    val relatedVideos by viewModel.relatedVideos.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val commentsTurnedOff by viewModel.commentsTurnedOff.collectAsStateWithLifecycle()
    val isLoadingComments by viewModel.isLoadingComments.collectAsStateWithLifecycle()
    val downloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDescriptionSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var localDisliked by remember(uiState.currentVideo?.id) { mutableStateOf(false) }
    var slideDownOffsetPx by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    val activity = context as? Activity

    // Handle fullscreen orientation + immersive system bars cleanly
    LaunchedEffect(uiState.isFullscreen, inPipMode) {
        val win = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(win, win.decorView)
        if (uiState.isFullscreen && !inPipMode) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insets.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val insets = WindowCompat.getInsetsController(act.window, act.window.decorView)
                insets.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = !inPipMode) {
        if (uiState.isFullscreen) {
            viewModel.setFullscreen(false)
        } else {
            viewModel.minimize()
        }
    }

    val video = uiState.currentVideo ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = slideDownOffsetPx
            }
            .background(MaterialTheme.colorScheme.background),
    ) {
        GestureVideoPlayer(
            player = viewModel.player,
            uiState = uiState,
            positionMsFlow = viewModel.positionMs,
            durationMsFlow = viewModel.durationMs,
            bufferedPositionMsFlow = viewModel.bufferedPositionMs,
            inPipMode = inPipMode,
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeekTo = viewModel::seekTo,
            onSeekBy = viewModel::seekBy,
            onMinimize = viewModel::minimize,
            onSlideDownOffset = { offset -> slideDownOffsetPx = offset },
            onToggleFullscreen = { viewModel.setFullscreen(!uiState.isFullscreen) },
            onEnterPip = onEnterPip,
            onOpenSettingsSheet = { showSettingsSheet = true },
            onToggleCaptions = {
                if (uiState.selectedCaption != null) {
                    viewModel.selectCaption(null)
                } else {
                    val best = uiState.captions.firstOrNull { !it.isAutoGenerated } ?: uiState.captions.firstOrNull()
                    if (best != null) viewModel.selectCaption(best)
                }
            },
            onTempSpeed2x = { active ->
                if (active) viewModel.setTemporarySpeed(2.0f) else viewModel.restoreSavedSpeed()
            },
            onRetry = viewModel::retry,
            onPlayerBoundsChanged = onPlayerBoundsChanged,
        )

        if (!uiState.isFullscreen && !inPipMode) {
            val descChannel = metadata?.description?.channel
            val displayChannelId = video.channelId.ifBlank { descChannel?.channelId.orEmpty() }
            val displayChannelName = video.channelName.ifBlank { descChannel?.name ?: "YouTube Channel" }
            val displayChannelAvatar = video.channelThumbnailUrl.ifBlank { descChannel?.avatarUrl.orEmpty() }
            val displayViews = metadata?.description?.viewCountText
                ?: video.viewCount.takeIf { it > 0L }?.let { "${formatViewCount(it)} views" }
            val displayDate = metadata?.description?.publishedDateText ?: video.uploadDate.takeIf { it.isNotBlank() }

            val downloadTask = downloads[video.id]
            val isDownloaded = !localState?.downloadedPath.isNullOrBlank()
            val isLiked = localState?.isLiked == true
            val isWatchLater = localState?.isWatchLater == true

            val likeBase = metadata?.dislikeData?.likes?.toLong() ?: video.likeCount
            val displayLikes = when {
                likeBase > 0L -> formatViewCount(likeBase + if (isLiked) 1L else 0L)
                isLiked -> "1"
                else -> "Like"
            }
            val dislikeBase = metadata?.dislikeData?.dislikes?.toLong() ?: 0L
            val displayDislikes = when {
                dislikeBase > 0L -> formatViewCount(dislikeBase + if (localDisliked) 1L else 0L)
                localDisliked -> "1"
                else -> "Dislike"
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                // Video title & metadata + clickable description banner
                item(key = "header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !uiState.isLocalFile) { showDescriptionSheet = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(6.dp))
                        val infoParts = listOfNotNull(
                            displayViews,
                            displayDate,
                            uiState.activeResolutionLabel.takeIf { it.isNotBlank() },
                            "...more".takeIf { !uiState.isLocalFile },
                        )
                        Text(
                            text = infoParts.joinToString("  •  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Channel row & Subscribe button
                if (!uiState.isLocalFile) {
                    item(key = "channel_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = displayChannelId.isNotBlank()) {
                                    viewModel.minimize()
                                    onChannelClick(displayChannelId)
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelAvatar(
                                avatarUrl = displayChannelAvatar,
                                channelName = displayChannelName,
                                size = 38.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayChannelName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                descChannel?.subscribersText?.takeIf { it.isNotBlank() }?.let { subs ->
                                    Text(
                                        text = subs,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (displayChannelId.isNotBlank()) {
                                Button(
                                    onClick = viewModel::toggleSubscribe,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSubscribed) {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        } else {
                                            MaterialTheme.colorScheme.onBackground
                                        },
                                        contentColor = if (isSubscribed) {
                                            MaterialTheme.colorScheme.onBackground
                                        } else {
                                            MaterialTheme.colorScheme.background
                                        },
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    if (isSubscribed) {
                                        Icon(
                                            imageVector = Icons.Filled.NotificationsActive,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = if (isSubscribed) "Subscribed" else "Subscribe",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Action pills bar (Like / Dislike RYD / Audio Boost / Download / Save / Share / PiP)
                item(key = "actions_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!uiState.isLocalFile) {
                            // Combined Like / Dislike capsule with RYD count
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable {
                                                if (!isLiked) localDisliked = false
                                                viewModel.toggleLike()
                                            }
                                            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                            contentDescription = "Like",
                                            tint = if (isLiked) YouTubeRed else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = displayLikes,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(18.dp)
                                            .background(MaterialTheme.colorScheme.outline),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { localDisliked = !localDisliked }
                                            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (localDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                            contentDescription = "Dislike",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = displayDislikes,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        ActionPill(
                            icon = Icons.Filled.PictureInPictureAlt,
                            label = "PiP",
                            onClick = onEnterPip,
                        )

                        if (!uiState.isLocalFile) {
                            ActionPill(
                                icon = when {
                                    isDownloaded || downloadTask?.isCompleted == true -> Icons.Filled.DownloadDone
                                    else -> Icons.Filled.Download
                                },
                                label = when {
                                    downloadTask != null && !downloadTask.isCompleted && downloadTask.error == null ->
                                        "${(downloadTask.progress * 100).toInt()}%"
                                    isDownloaded -> "Saved"
                                    else -> "Download"
                                },
                                highlighted = isDownloaded,
                                onClick = { showDownloadSheet = true },
                            )

                            ActionPill(
                                icon = if (isWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                label = "Watch Later",
                                highlighted = isWatchLater,
                                onClick = viewModel::toggleWatchLater,
                            )

                            ActionPill(
                                icon = Icons.Filled.PlaylistAdd,
                                label = "Playlist",
                                onClick = { showPlaylistSheet = true },
                            )

                            ActionPill(
                                icon = Icons.Filled.Share,
                                label = "Share",
                                onClick = { onShareVideo(video.id, video.title) },
                            )
                        }
                    }
                }

                // Comments preview card
                if (!uiState.isLocalFile) {
                    item(key = "comments_preview") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .clickable { showCommentsSheet = true },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Comments",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    metadata?.commentsTotalText?.let { count ->
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = count,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                val topComment = comments.firstOrNull()
                                Text(
                                    text = when {
                                        commentsTurnedOff -> "Comments are turned off."
                                        topComment != null -> "${topComment.author}: ${topComment.text}"
                                        isLoadingComments -> "Loading comments..."
                                        else -> "Tap to view comments"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (relatedVideos.isNotEmpty()) {
                        item(key = "up_next_header") {
                            Text(
                                text = "Up next",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }

                        items(relatedVideos, key = { "rel_${it.id}" }) { rel ->
                            CompactVideoRow(
                                video = rel,
                                onClick = {
                                    val idx = relatedVideos.indexOf(rel)
                                    val nextQueue = if (idx >= 0) relatedVideos.drop(idx + 1) else relatedVideos
                                    viewModel.playVideo(rel, queue = nextQueue)
                                },
                            )
                        }

                        item(key = "load_more_related") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = viewModel::loadMoreRelated) {
                                    Text("Load more related videos")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Quality, Captions & Playback Speed Sheet
    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Video Quality",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (uiState.activeResolutionLabel.isNotBlank()) {
                        Text(
                            text = uiState.activeResolutionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = YouTubeRed,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.availableQualities.forEach { q ->
                        val selected = uiState.selectedQuality == q
                        Surface(
                            onClick = {
                                viewModel.selectQuality(q)
                                showSettingsSheet = false
                            },
                            color = if (selected) YouTubeRed else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = q.label,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f).forEach { spd ->
                        val selected = kotlin.math.abs(uiState.playbackSpeed - spd) < 0.01f
                        Surface(
                            onClick = { viewModel.setPlaybackSpeed(spd) },
                            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "${spd}x",
                                color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                if (uiState.captions.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "Captions / Subtitles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val offSelected = uiState.selectedCaption == null
                        Surface(
                            onClick = { viewModel.selectCaption(null) },
                            color = if (offSelected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "Off",
                                color = if (offSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                        uiState.captions.forEach { cap ->
                            val selected = uiState.selectedCaption?.languageCode == cap.languageCode
                            Surface(
                                onClick = { viewModel.selectCaption(cap) },
                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = cap.label,
                                    color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Description & Chapters Sheet
    if (showDescriptionSheet) {
        ModalBottomSheet(onDismissRequest = { showDescriptionSheet = false }) {
            val desc = metadata?.description
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item {
                    Text(
                        text = "Description",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        desc?.viewCountText?.let { FactoidBox(it, "Views", Modifier.weight(1f)) }
                        desc?.publishedDateText?.let { FactoidBox(it, "Published", Modifier.weight(1f)) }
                        metadata?.dislikeData?.likes?.takeIf { it > 0 }?.let {
                            FactoidBox(formatViewCount(it.toLong()), "Likes", Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                }

                // Tappable chapter timestamps from description spans
                val timestamps = desc?.description?.spans
                    ?.mapNotNull { span ->
                        val ts = span.target as? RichTextTarget.Timestamp ?: return@mapNotNull null
                        val lineText = desc.description.text.substring(span.start, (span.start + span.length).coerceAtMost(desc.description.text.length))
                        ts.seconds to lineText
                    }
                    .orEmpty()
                if (timestamps.isNotEmpty()) {
                    item {
                        Text("Chapters / Timestamps", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            timestamps.take(20).forEach { (sec, label) ->
                                Surface(
                                    onClick = {
                                        viewModel.seekTo(sec * 1000L)
                                        showDescriptionSheet = false
                                    },
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = label,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }

                item {
                    Text(
                        text = desc?.description?.text?.ifBlank { video.description }
                            ?: video.description.ifBlank { "No description available." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    // Comments Sheet
    if (showCommentsSheet) {
        ModalBottomSheet(onDismissRequest = { showCommentsSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Comments ${metadata?.commentsTotalText?.let { "($it)" }.orEmpty()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { showCommentsSheet = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                ) {
                    if (commentsTurnedOff) {
                        item {
                            Text("Comments are turned off.", modifier = Modifier.padding(16.dp))
                        }
                    } else if (comments.isEmpty() && isLoadingComments) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = YouTubeRed)
                            }
                        }
                    } else {
                        items(comments, key = { it.id }) { comment ->
                            CommentItemRow(comment)
                        }
                        item {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = viewModel::loadMoreComments) {
                                    Text(if (isLoadingComments) "Loading..." else "Load more comments")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Save to Playlist Sheet
    if (showPlaylistSheet) {
        var newPlaylistTitle by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showPlaylistSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text("Save to playlist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newPlaylistTitle,
                        onValueChange = { newPlaylistTitle = it },
                        placeholder = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (newPlaylistTitle.isNotBlank()) {
                                viewModel.createPlaylistAndAdd(newPlaylistTitle)
                                newPlaylistTitle = ""
                                showPlaylistSheet = false
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                    }
                }
                Spacer(Modifier.height(12.dp))
                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.addToPlaylist(pl.id)
                                showPlaylistSheet = false
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(pl.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }

    // Download Quality Dialog (supports up to 4K)
    if (showDownloadSheet) {
        AlertDialog(
            onDismissRequest = { showDownloadSheet = false },
            title = { Text("Download Video") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose offline resolution (saved ad-free for offline playback):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(
                        VideoQualityOption.UHD_4K,
                        VideoQualityOption.QHD_2K,
                        VideoQualityOption.FHD_1080,
                        VideoQualityOption.HD_720,
                        VideoQualityOption.SD_480,
                    ).forEach { q ->
                        OutlinedButton(
                            onClick = {
                                viewModel.startDownload(q)
                                showDownloadSheet = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(q.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadSheet = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (highlighted) YouTubeRed.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) YouTubeRed else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) YouTubeRed else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun FactoidBox(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CommentItemRow(comment: Comment) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ChannelAvatar(
            avatarUrl = comment.authorThumbnail,
            channelName = comment.author,
            size = 32.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.author,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
                if (comment.publishedTime.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = comment.publishedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (comment.isPinned) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Pinned",
                        style = MaterialTheme.typography.labelSmall,
                        color = YouTubeRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (comment.likeCount > 0 || comment.replyCount > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        comment.likeCount.takeIf { it > 0 }?.let { "👍 ${formatViewCount(it.toLong())}" },
                        comment.replyCount.takeIf { it > 0 }?.let { "${it} replies" },
                    ).joinToString("   "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
