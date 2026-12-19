package io.github.aedev.flowmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.model.ArtistItemUi
import io.github.aedev.flowmusic.data.model.MoodGenreUi
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.AlbumArtwork
import io.github.aedev.flowmusic.ui.components.ArtistAvatar
import io.github.aedev.flowmusic.ui.components.ArtworkImage
import io.github.aedev.flowmusic.ui.components.TrackRow
import io.github.aedev.flowmusic.ui.viewmodel.HomeViewModel
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    currentTrackId: String?,
    downloadedIds: Set<String>,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onTrackClick: (MusicTrack, List<MusicTrack>, String) -> Unit,
    onTrackMoreClick: (MusicTrack) -> Unit,
    onPlaylistClick: (MusicPlaylist) -> Unit,
    onArtistClick: (String) -> Unit,
    onMoodClick: (MoodGenreUi) -> Unit,
    onSettingsClick: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val recentTracks by viewModel.recentTracks.collectAsState()
    val likedTracks by viewModel.likedTracks.collectAsState()
    val localTracks by viewModel.localTracks.collectAsState()

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night"
        }
    }

    val allFeedTracks = remember(state.feed, recentTracks, likedTracks) {
        (state.feed.chartTracks + state.feed.shelves.flatMap { it.tracks } + recentTracks + likedTracks)
            .distinctBy { it.videoId }
    }

    val speedDialTracks = remember(recentTracks, likedTracks, allFeedTracks, localTracks) {
        (recentTracks + likedTracks + allFeedTracks + localTracks)
            .distinctBy { it.videoId }
            .take(5)
    }

    val feedArtists = remember(state.feed.shelves) {
        state.feed.shelves.flatMap { it.artists }.distinctBy { it.id }
    }

    val quickPicks = remember(state.feed, allFeedTracks) {
        val quickShelf = state.feed.shelves.firstOrNull {
            it.title.contains("Quick", ignoreCase = true) || it.tracks.isNotEmpty()
        }
        (quickShelf?.tracks.orEmpty() + state.feed.chartTracks).distinctBy { it.videoId }.take(12)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top header matching Assets/Music.jpeg + Spotify greeting
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Raivo Music",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onSettingsClick) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }

        if (state.feed.chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                items(state.feed.chips, key = { it.title }) { chip ->
                    FilterChip(
                        selected = state.selectedChip == chip,
                        onClick = { viewModel.selectChip(chip) },
                        label = { Text(chip.title) },
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.feed.shelves.isEmpty() && speedDialTracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                state.error != null && state.feed.shelves.isEmpty() && speedDialTracks.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.error ?: "Unable to load music",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = viewModel::refresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry")
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Speed Dial 2-column grid (Assets/Music.jpeg)
                        if (speedDialTracks.isNotEmpty()) {
                            item(key = "speed_dial", contentType = "speed_dial") {
                                SpeedDialSection(
                                    tracks = speedDialTracks,
                                    onShufflePlay = {
                                        val pool = (allFeedTracks + speedDialTracks).distinctBy { it.videoId }
                                        if (pool.isNotEmpty()) {
                                            val shuffled = pool.shuffled()
                                            onTrackClick(shuffled.first(), shuffled, "Speed Dial Shuffle")
                                        }
                                    },
                                    onTrackClick = { track ->
                                        onTrackClick(track, speedDialTracks, "Speed Dial")
                                    },
                                )
                            }
                        }

                        // Personalized suggestions based on what the user is playing / recently played
                        items(
                            items = state.personalizedShelves,
                            key = { "personal_${it.title}" },
                            contentType = { "track_shelf" },
                        ) { shelf ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = shelf.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(shelf.tracks, key = { "ptr_${shelf.title}_${it.videoId}" }) { tr ->
                                        SquareTrackCard(
                                            track = tr,
                                            onClick = { onTrackClick(tr, shelf.tracks, shelf.title) },
                                        )
                                    }
                                }
                            }
                        }

                        // Artists for you (Scalloped avatars like Assets/Music.jpeg)
                        if (feedArtists.isNotEmpty()) {
                            item(key = "artists_for_you") {
                                ArtistsRowSection(
                                    title = "Artists for you",
                                    artists = feedArtists,
                                    onArtistClick = onArtistClick,
                                )
                            }
                        }

                        // Quick Picks
                        if (quickPicks.isNotEmpty()) {
                            item(key = "quick_picks_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Quick picks",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            onTrackClick(quickPicks.first(), quickPicks, "Quick Picks")
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Play all")
                                    }
                                }
                            }
                            items(quickPicks.take(6), key = { "qp_${it.videoId}" }) { track ->
                                TrackRow(
                                    track = track,
                                    isPlaying = track.videoId == currentTrackId,
                                    isDownloaded = track.videoId in downloadedIds,
                                    onClick = { onTrackClick(track, quickPicks, "Quick Picks") },
                                    onMoreClick = { onTrackMoreClick(track) },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }

                        // New Releases
                        if (state.feed.newReleases.isNotEmpty()) {
                            item(key = "new_releases") {
                                PlaylistShelfSection(
                                    title = "New releases",
                                    playlists = state.feed.newReleases,
                                    onPlaylistClick = onPlaylistClick,
                                )
                            }
                        }

                        // Dynamic Home Shelves from YouTube Music
                        items(state.feed.shelves, key = { "shelf_${it.title}" }) { shelf ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = shelf.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                if (shelf.playlists.isNotEmpty()) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(shelf.playlists, key = { "pl_${shelf.title}_${it.id}" }) { pl ->
                                            PlaylistCard(playlist = pl, onClick = { onPlaylistClick(pl) })
                                        }
                                    }
                                }
                                if (shelf.tracks.isNotEmpty()) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(shelf.tracks, key = { "tr_${shelf.title}_${it.videoId}" }) { tr ->
                                            SquareTrackCard(
                                                track = tr,
                                                onClick = { onTrackClick(tr, shelf.tracks, shelf.title) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Moods & Genres strip
                        if (state.feed.moods.isNotEmpty()) {
                            item(key = "moods") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "Moods & genres",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(state.feed.moods, key = { it.title + it.params.orEmpty() }) { mood ->
                                            MoodChipCard(mood = mood, onClick = { onMoodClick(mood) })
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
}

@Composable
private fun SpeedDialSection(
    tracks: List<MusicTrack>,
    onShufflePlay: () -> Unit,
    onTrackClick: (MusicTrack) -> Unit,
) {
    val cells: List<MusicTrack?> = listOf(null) + tracks.take(5)
    val rows = cells.chunked(2)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Speed dial",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { item ->
                    if (item == null) {
                        Surface(
                            onClick = onShufflePlay,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Shuffle play",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = { onTrackClick(item) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtworkImage(
                                    url = item.listThumbnailUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(58.dp),
                                    shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ArtistsRowSection(
    title: String,
    artists: List<ArtistItemUi>,
    onArtistClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(artists, key = { it.id }) { artist ->
                Column(
                    modifier = Modifier
                        .width(100.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onArtistClick(artist.id) }
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtistAvatar(
                        url = artist.thumbnailUrl,
                        contentDescription = artist.name,
                        modifier = Modifier.size(92.dp),
                        scalloped = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistShelfSection(
    title: String,
    playlists: List<MusicPlaylist>,
    onPlaylistClick: (MusicPlaylist) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { pl ->
                PlaylistCard(playlist = pl, onClick = { onPlaylistClick(pl) })
            }
        }
    }
}

@Composable
fun PlaylistCard(
    playlist: MusicPlaylist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        AlbumArtwork(
            url = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            cornerRadius = 12.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = playlist.author.ifBlank { playlist.year?.toString().orEmpty() }
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SquareTrackCard(
    track: MusicTrack,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        ArtworkImage(
            url = track.highResThumbnailUrl,
            contentDescription = track.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoodChipCard(
    mood: MoodGenreUi,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.height(52.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(52.dp)
                    .background(Color(mood.stripeColor.toInt())),
            )
            Text(
                text = mood.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
