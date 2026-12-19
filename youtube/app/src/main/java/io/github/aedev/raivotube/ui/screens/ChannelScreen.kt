package io.github.aedev.raivotube.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.innertube.pages.renderer.FeedItem
import io.github.aedev.raivotube.ui.components.ChannelAvatar
import io.github.aedev.raivotube.ui.components.CompactVideoRow
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.ui.viewmodel.ChannelViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelId: String,
    viewModel: ChannelViewModel,
    onBack: () -> Unit,
    onVideoClick: (Video, List<Video>) -> Unit,
    onPlaylistClick: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isSubscribed.collectAsStateWithLifecycle()

    LaunchedEffect(channelId) {
        viewModel.load(channelId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Text(
                    text = state.page?.header?.title ?: "Channel",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )

        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YouTubeRed)
                }
            }

            state.error != null || state.page == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.error ?: "Unable to load channel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            else -> {
                val page = state.page!!
                val header = page.header
                val tabContent = state.tabContent

                val flattenedVideos = remember(tabContent) {
                    buildList {
                        tabContent?.items?.forEach { item ->
                            when (item) {
                                is FeedItem.VideoItem -> add(item.video)
                                is FeedItem.ShortItem -> add(item.video)
                                else -> Unit
                            }
                        }
                        tabContent?.sections?.forEach { shelf ->
                            shelf.items.forEach { item ->
                                when (item) {
                                    is FeedItem.VideoItem -> add(item.video)
                                    is FeedItem.ShortItem -> add(item.video)
                                    else -> Unit
                                }
                            }
                        }
                    }.distinctBy { it.id }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    if (!header.bannerUrl.isNullOrBlank()) {
                        item(key = "banner") {
                            AsyncImage(
                                model = header.bannerUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .padding(horizontal = 12.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    }

                    item(key = "channel_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChannelAvatar(
                                    avatarUrl = header.avatarUrl,
                                    channelName = header.title,
                                    size = 64.dp,
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = header.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (header.isVerified) {
                                            Spacer(Modifier.width(5.dp))
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Verified",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    val stats = listOfNotNull(
                                        header.handle,
                                        header.subscriberCountText,
                                        header.videoCountText,
                                    ).joinToString(" • ")
                                    if (stats.isNotBlank()) {
                                        Text(
                                            text = stats,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            if (!header.description.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = header.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = viewModel::toggleSubscribe,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.onBackground,
                                    contentColor = if (isSubscribed) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.background,
                                ),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (isSubscribed) "Subscribed" else "Subscribe",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (page.tabs.isNotEmpty()) {
                        item(key = "channel_tabs") {
                            ScrollableTabRow(
                                selectedTabIndex = state.selectedTabIndex.coerceIn(0, (page.tabs.size - 1).coerceAtLeast(0)),
                                containerColor = MaterialTheme.colorScheme.background,
                                edgePadding = 12.dp,
                            ) {
                                page.tabs.forEachIndexed { idx, tab ->
                                    Tab(
                                        selected = idx == state.selectedTabIndex,
                                        onClick = { viewModel.selectTab(idx) },
                                        text = { Text(tab.title) },
                                    )
                                }
                            }
                        }
                    }

                    if (state.isLoadingTab) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = YouTubeRed)
                            }
                        }
                    } else if (tabContent != null) {
                        items(tabContent.items, key = { "tab_${it.hashCode()}" }) { item ->
                            ChannelFeedItemRow(item, flattenedVideos, onVideoClick, onPlaylistClick)
                        }
                        tabContent.sections.forEach { shelf ->
                            if (!shelf.title.isNullOrBlank()) {
                                item(key = "shelf_title_${shelf.id}") {
                                    Text(
                                        text = shelf.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            items(shelf.items, key = { "sh_${shelf.id}_${it.hashCode()}" }) { item ->
                                ChannelFeedItemRow(item, flattenedVideos, onVideoClick, onPlaylistClick)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelFeedItemRow(
    item: FeedItem,
    queue: List<Video>,
    onVideoClick: (Video, List<Video>) -> Unit,
    onPlaylistClick: (String) -> Unit,
) {
    when (item) {
        is FeedItem.VideoItem -> CompactVideoRow(video = item.video, onClick = { onVideoClick(item.video, queue) })
        is FeedItem.ShortItem -> CompactVideoRow(video = item.video, onClick = { onVideoClick(item.video, queue) })
        is FeedItem.PlaylistItem -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaylistClick(item.playlist.id) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(30.dp), tint = YouTubeRed)
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.playlist.videoCount} videos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        else -> Unit
    }
}
