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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aedev.flowmusic.data.model.ArtistRelease
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.AlbumArtwork
import io.github.aedev.flowmusic.ui.components.ArtistAvatar
import io.github.aedev.flowmusic.ui.components.TrackRow
import io.github.aedev.flowmusic.ui.viewmodel.ArtistViewModel

@Composable
fun ArtistScreen(
    channelId: String,
    viewModel: ArtistViewModel,
    currentTrackId: String?,
    downloadedIds: Set<String>,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayQueue: (List<MusicTrack>, Int, Boolean, String) -> Unit,
    onTrackMoreClick: (MusicTrack) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (MusicPlaylist) -> Unit,
    onArtistClick: (String) -> Unit,
) {
    LaunchedEffect(channelId) {
        viewModel.load(channelId)
    }

    val state by viewModel.uiState.collectAsState()

    when {
        state.isLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        state.artist == null -> {
            Column(modifier = Modifier.fillMaxSize()) {
                IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.error ?: "Artist unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        else -> {
            val artist = state.artist!!
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomContentPadding + 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Hero banner matching Assets/Artist.jpeg
                item(key = "artist_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp),
                    ) {
                        AsyncImage(
                            model = artist.thumbnailUrl,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.background,
                                        ),
                                    ),
                                ),
                        )
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        val stats = listOfNotNull(artist.subscriberCountText, artist.monthlyListenersText)
                            .filter { it.isNotBlank() }
                        stats.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    if (artist.topTracks.isNotEmpty()) {
                                        onPlayQueue(artist.topTracks, 0, false, artist.name)
                                    }
                                },
                                enabled = artist.topTracks.isNotEmpty(),
                                shape = CircleShape,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play")
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    if (artist.topTracks.isNotEmpty()) {
                                        onPlayQueue(artist.topTracks, 0, true, artist.name)
                                    }
                                },
                                enabled = artist.topTracks.isNotEmpty(),
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                            }
                        }

                        if (!artist.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = artist.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (artist.topTracks.isNotEmpty()) {
                    item(key = "popular_header") {
                        Text(
                            text = "Popular",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    itemsIndexed(artist.topTracks.take(10), key = { idx, tr -> "top_${tr.videoId}_$idx" }) { idx, track ->
                        TrackRow(
                            track = track,
                            isPlaying = track.videoId == currentTrackId,
                            isDownloaded = track.videoId in downloadedIds,
                            indexNumber = idx + 1,
                            onClick = { onPlayQueue(artist.topTracks, idx, false, artist.name) },
                            onMoreClick = { onTrackMoreClick(track) },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                if (artist.albums.isNotEmpty()) {
                    item(key = "albums_shelf") {
                        ReleaseShelf(
                            title = "Albums",
                            releases = artist.albums,
                            onReleaseClick = { onOpenAlbum(it.id) },
                        )
                    }
                }

                if (artist.singles.isNotEmpty()) {
                    item(key = "singles_shelf") {
                        ReleaseShelf(
                            title = "Singles & EPs",
                            releases = artist.singles,
                            onReleaseClick = { onOpenAlbum(it.id) },
                        )
                    }
                }

                if (artist.featuredOn.isNotEmpty()) {
                    item(key = "featured_shelf") {
                        Column(
                            modifier = Modifier.padding(top = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Featured on",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(artist.featuredOn, key = { "feat_${it.id}" }) { pl ->
                                    PlaylistCard(playlist = pl, onClick = { onOpenPlaylist(pl) })
                                }
                            }
                        }
                    }
                }

                if (artist.similarArtists.isNotEmpty()) {
                    item(key = "similar_artists") {
                        Column(
                            modifier = Modifier.padding(top = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Fans might also like",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(artist.similarArtists, key = { "sim_${it.id}" }) { sim ->
                                    Column(
                                        modifier = Modifier
                                            .width(96.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onArtistClick(sim.id) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        ArtistAvatar(
                                            url = sim.thumbnailUrl,
                                            contentDescription = sim.name,
                                            modifier = Modifier.size(88.dp),
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = sim.name,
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
                }
            }
        }
    }
}

@Composable
private fun ReleaseShelf(
    title: String,
    releases: List<ArtistRelease>,
    onReleaseClick: (ArtistRelease) -> Unit,
) {
    Column(
        modifier = Modifier.padding(top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(releases, key = { "rel_${it.id}" }) { release ->
                Column(
                    modifier = Modifier
                        .width(142.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onReleaseClick(release) },
                ) {
                    AlbumArtwork(
                        url = release.thumbnailUrl,
                        contentDescription = release.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 12.dp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!release.year.isNullOrBlank()) {
                        Text(
                            text = release.year,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
