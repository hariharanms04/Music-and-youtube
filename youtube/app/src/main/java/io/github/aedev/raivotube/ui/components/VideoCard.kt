package io.github.aedev.raivotube.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.utils.formatViewCount

@Composable
fun VideoFeedCard(
    video: Video,
    onClick: () -> Unit,
    onChannelClick: ((String) -> Unit)? = null,
    onWatchLaterClick: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(bottom = 14.dp),
    ) {
        VideoThumbnailBox(
            videoId = video.id,
            thumbnailUrl = video.thumbnailUrl,
            durationSeconds = video.duration,
            isLive = video.isLive,
            isShort = video.isShort,
            cornerRadius = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ChannelAvatar(
                avatarUrl = video.channelThumbnailUrl,
                channelName = video.channelName,
                size = 38.dp,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable(enabled = onChannelClick != null && video.channelId.isNotBlank()) {
                        onChannelClick?.invoke(video.channelId)
                    },
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val meta = buildVideoMetaLine(video)
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onWatchLaterClick != null || onDownloadClick != null) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (onWatchLaterClick != null) {
                            DropdownMenuItem(
                                text = { Text("Save to Watch Later") },
                                onClick = {
                                    menuExpanded = false
                                    onWatchLaterClick()
                                },
                            )
                        }
                        if (onDownloadClick != null) {
                            DropdownMenuItem(
                                text = { Text("Download") },
                                onClick = {
                                    menuExpanded = false
                                    onDownloadClick()
                                },
                            )
                        }
                        if (onChannelClick != null && video.channelId.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Go to channel") },
                                onClick = {
                                    menuExpanded = false
                                    onChannelClick(video.channelId)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactVideoRow(
    video: Video,
    onClick: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VideoThumbnailBox(
            videoId = video.id,
            thumbnailUrl = video.thumbnailUrl,
            durationSeconds = video.duration,
            isLive = video.isLive,
            isShort = video.isShort,
            cornerRadius = 8.dp,
            modifier = Modifier.width(152.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            if (video.channelName.isNotBlank()) {
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val stats = listOfNotNull(
                video.viewCount.takeIf { it > 0L }?.let { "${formatViewCount(it)} views" },
                video.uploadDate.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            if (stats.isNotBlank()) {
                Text(
                    text = stats,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailingContent?.invoke()
    }
}

fun buildVideoMetaLine(video: Video): String =
    listOfNotNull(
        video.channelName.takeIf { it.isNotBlank() },
        video.viewCount.takeIf { it > 0L }?.let { "${formatViewCount(it)} views" },
        video.uploadDate.takeIf { it.isNotBlank() },
    ).joinToString(" • ")
