package io.github.aedev.flowmusic.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.AlbumArtwork
import io.github.aedev.flowmusic.ui.components.TrackRow
import io.github.aedev.flowmusic.ui.viewmodel.CollectionViewModel

@Composable
fun CollectionScreen(
    type: String,
    id: String,
    viewModel: CollectionViewModel,
    currentTrackId: String?,
    downloadedIds: Set<String>,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayQueue: (List<MusicTrack>, Int, Boolean, String) -> Unit,
    onTrackMoreClick: (MusicTrack) -> Unit,
    onDownloadAll: (List<MusicTrack>) -> Unit,
    onArtistClick: (String) -> Unit,
) {
    LaunchedEffect(type, id) {
        viewModel.load(type, id)
    }

    val state by viewModel.uiState.collectAsState()
    var sortByTitle by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { sortByTitle = !sortByTitle }) {
                Icon(
                    imageVector = Icons.Rounded.Sort,
                    contentDescription = "Sort tracks",
                    tint = if (sortByTitle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.details == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.error ?: "Not found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                val details = state.details!!
                val displayTracks = remember(details.tracks, sortByTitle) {
                    if (sortByTitle) details.tracks.sortedBy { it.title.lowercase() } else details.tracks
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Header matching Assets/Album.jpeg
                    item(key = "collection_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AlbumArtwork(
                                url = details.thumbnailUrl,
                                contentDescription = details.title,
                                modifier = Modifier.size(210.dp),
                                cornerRadius = 18.dp,
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = if (details.isAlbum) "Album" else "Playlist",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = details.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (details.author.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = details.author,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.clickable(enabled = !details.authorId.isNullOrBlank()) {
                                        details.authorId?.let(onArtistClick)
                                    },
                                )
                            }

                            val meta = listOfNotNull(
                                details.dateText,
                                "${displayTracks.size} songs",
                                details.durationText?.takeIf { it.isNotBlank() && it != details.author },
                            ).joinToString(" • ")

                            if (meta.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Play + Shuffle Expressive Buttons (Assets/Album.jpeg)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        if (displayTracks.isNotEmpty()) {
                                            onPlayQueue(displayTracks, 0, false, details.title)
                                        }
                                    },
                                    enabled = displayTracks.isNotEmpty(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play")
                                }

                                FilledTonalButton(
                                    onClick = {
                                        if (displayTracks.isNotEmpty()) {
                                            onPlayQueue(displayTracks, 0, true, details.title)
                                        }
                                    },
                                    enabled = displayTracks.isNotEmpty(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                            }

                            if (displayTracks.any { !it.isLocal }) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(onClick = { onDownloadAll(displayTracks.filter { !it.isLocal }) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download all")
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    if (displayTracks.isEmpty()) {
                        item(key = "empty_tracks") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No tracks yet",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(displayTracks, key = { idx, tr -> "${tr.videoId}_$idx" }) { idx, track ->
                            TrackRow(
                                track = track,
                                isPlaying = track.videoId == currentTrackId,
                                isDownloaded = track.videoId in downloadedIds,
                                indexNumber = idx + 1,
                                onClick = { onPlayQueue(displayTracks, idx, false, details.title) },
                                onMoreClick = { onTrackMoreClick(track) },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }

                    if (details.continuation != null) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = viewModel::loadMoreRemoteTracks) {
                                    Text("Load more tracks")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
