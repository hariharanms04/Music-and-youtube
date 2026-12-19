package io.github.aedev.flowmusic.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.TrackRow
import io.github.aedev.flowmusic.ui.viewmodel.BrowseViewModel

@Composable
fun BrowseScreen(
    title: String,
    browseId: String,
    params: String?,
    viewModel: BrowseViewModel,
    currentTrackId: String?,
    downloadedIds: Set<String>,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onTrackClick: (MusicTrack, List<MusicTrack>, String) -> Unit,
    onTrackMoreClick: (MusicTrack) -> Unit,
    onPlaylistClick: (MusicPlaylist) -> Unit,
) {
    LaunchedEffect(browseId, params) {
        viewModel.load(title, browseId, params)
    }

    val state by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.shelves, key = { it.title }) { shelf ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (shelf.title.isNotBlank()) {
                            Text(
                                text = shelf.title,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        if (shelf.playlists.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(shelf.playlists, key = { "bpl_${it.id}" }) { pl ->
                                    PlaylistCard(playlist = pl, onClick = { onPlaylistClick(pl) })
                                }
                            }
                        }
                        if (shelf.tracks.isNotEmpty()) {
                            shelf.tracks.forEach { tr ->
                                TrackRow(
                                    track = tr,
                                    isPlaying = tr.videoId == currentTrackId,
                                    isDownloaded = tr.videoId in downloadedIds,
                                    onClick = { onTrackClick(tr, shelf.tracks, state.title) },
                                    onMoreClick = { onTrackMoreClick(tr) },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
