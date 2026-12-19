package io.github.aedev.flowmusic.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.model.MoodGenreUi
import io.github.aedev.flowmusic.data.model.MusicPlaylist
import io.github.aedev.flowmusic.data.model.MusicTrack
import io.github.aedev.flowmusic.ui.components.AlbumArtwork
import io.github.aedev.flowmusic.ui.components.ArtistAvatar
import io.github.aedev.flowmusic.ui.components.ArtworkImage
import io.github.aedev.flowmusic.ui.components.TrackRow
import io.github.aedev.flowmusic.ui.viewmodel.SearchViewModel

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    currentTrackId: String?,
    downloadedIds: Set<String>,
    bottomContentPadding: Dp,
    onTrackClick: (MusicTrack, List<MusicTrack>, String) -> Unit,
    onTrackMoreClick: (MusicTrack) -> Unit,
    onPlaylistClick: (MusicPlaylist) -> Unit,
    onArtistClick: (String) -> Unit,
    onMoodClick: (MoodGenreUi) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val history by viewModel.searchHistory.collectAsState()
    val likedIds by viewModel.likedIds.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun dismissKeyboardAndFocus() {
        keyboard?.hide()
        focusManager.clearFocus()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.query.isBlank() && !state.hasSubmitted) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = { Text("What do you want to listen to?") },
            leadingIcon = {
                if (state.hasSubmitted || state.query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            viewModel.clearQuery()
                            dismissKeyboardAndFocus()
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Clear search")
                    }
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                }
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            viewModel.clearQuery()
                            dismissKeyboardAndFocus()
                        },
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    dismissKeyboardAndFocus()
                    viewModel.submitSearch()
                },
            ),
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.query.isBlank() -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = bottomContentPadding + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (history.isNotEmpty()) {
                        item(key = "recent_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Recent searches",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = viewModel::clearSearchHistory) {
                                    Text("Clear")
                                }
                            }
                        }
                        items(history, key = { "hist_$it" }) { q ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        dismissKeyboardAndFocus()
                                        viewModel.submitSearch(q)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = q,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { viewModel.deleteHistoryQuery(q) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    state.moodCategories.forEach { (groupTitle, items) ->
                        item(key = "cat_title_$groupTitle") {
                            Text(
                                text = groupTitle,
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        items(items.chunked(2), key = { pair -> "cat_row_${pair.joinToString { it.title }}" }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { mood ->
                                    BrowseMoodTile(
                                        mood = mood,
                                        onClick = { onMoodClick(mood) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            !state.hasSubmitted -> {
                val queries = state.suggestedQueries.take(5)
                val recommendedSongs = state.suggestedSongs
                if (state.isLoadingSuggestions && queries.isEmpty() && recommendedSongs.isEmpty()) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp,
                        bottom = bottomContentPadding + 16.dp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(queries, key = { "sug_$it" }) { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    dismissKeyboardAndFocus()
                                    viewModel.submitSearch(suggestion)
                                }
                                .padding(vertical = 11.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            val typed = state.query.trim()
                            val matchIdx = if (typed.isNotEmpty()) suggestion.indexOf(typed, ignoreCase = true) else -1
                            val annotated = buildAnnotatedString {
                                if (matchIdx == 0) {
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                        append(suggestion.substring(0, typed.length))
                                    }
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) {
                                        append(suggestion.substring(typed.length))
                                    }
                                } else {
                                    append(suggestion)
                                }
                            }
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { viewModel.onQueryChange(suggestion) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = "Fill",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (recommendedSongs.isNotEmpty()) {
                        item(key = "sug_songs_spacer") {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        items(recommendedSongs, key = { "sug_song_${it.videoId}" }) { track ->
                            val isPlaying = track.videoId == currentTrackId
                            val isSaved = track.videoId in likedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        dismissKeyboardAndFocus()
                                        onTrackClick(track, recommendedSongs, "Search Suggestion")
                                    }
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtworkImage(
                                    url = track.listThumbnailUrl,
                                    contentDescription = track.title,
                                    modifier = Modifier.size(50.dp),
                                    shape = RoundedCornerShape(6.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Song • ${track.artist}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        dismissKeyboardAndFocus()
                                        onTrackMoreClick(track)
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleLike(track) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Outlined.AddCircleOutline,
                                        contentDescription = if (isSaved) "Saved to Liked" else "Save song",
                                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (state.suggestedArtists.isNotEmpty()) {
                        items(state.suggestedArtists, key = { "sug_art_${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        dismissKeyboardAndFocus()
                                        onArtistClick(artist.id)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtistAvatar(
                                    url = artist.thumbnailUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(50.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Artist",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (state.suggestedPlaylists.isNotEmpty()) {
                        items(state.suggestedPlaylists, key = { "sug_pl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        dismissKeyboardAndFocus()
                                        onPlaylistClick(pl)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtworkImage(
                                    url = pl.thumbnailUrl,
                                    contentDescription = pl.title,
                                    modifier = Modifier.size(50.dp),
                                    shape = RoundedCornerShape(6.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${if (pl.isAlbum) "Album" else "Playlist"} • ${pl.author}",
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
            }

            state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            else -> {
                val filters = listOf("All", "Songs", "Albums", "Artists", "Playlists", "Local")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filters) { f ->
                        FilterChip(
                            selected = state.selectedFilter == f,
                            onClick = { viewModel.setFilter(f) },
                            label = { Text(f) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val showAll = state.selectedFilter == "All"

                    // Top Result card in All view
                    if (showAll && state.results.topTrack != null) {
                        val top = state.results.topTrack!!
                        item(key = "top_result") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text("Top result", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    onClick = {
                                        dismissKeyboardAndFocus()
                                        onTrackClick(top, state.results.songs, "Search: ${state.query}")
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ArtworkImage(
                                            url = top.highResThumbnailUrl,
                                            contentDescription = top.title,
                                            modifier = Modifier.size(68.dp),
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = top.title,
                                                style = MaterialTheme.typography.titleLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "Song • ${top.artist}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if ((showAll || state.selectedFilter == "Songs") && state.results.songs.isNotEmpty()) {
                        item(key = "songs_header") {
                            Text(
                                text = "Songs",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        val songList = if (showAll) state.results.songs.take(6) else state.results.songs
                        items(songList, key = { "res_song_${it.videoId}" }) { track ->
                            TrackRow(
                                track = track,
                                isPlaying = track.videoId == currentTrackId,
                                isDownloaded = track.videoId in downloadedIds,
                                onClick = {
                                    dismissKeyboardAndFocus()
                                    onTrackClick(track, state.results.songs, "Search: ${state.query}")
                                },
                                onMoreClick = {
                                    dismissKeyboardAndFocus()
                                    onTrackMoreClick(track)
                                },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }

                    if ((showAll || state.selectedFilter == "Artists") && state.results.artists.isNotEmpty()) {
                        item(key = "artists_header") {
                            Text(
                                text = "Artists",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        val artistList = if (showAll) state.results.artists.take(4) else state.results.artists
                        items(artistList, key = { "res_art_${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onArtistClick(artist.id) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtistAvatar(
                                    url = artist.thumbnailUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(52.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        artist.subtitle ?: "Artist",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if ((showAll || state.selectedFilter == "Albums") && state.results.albums.isNotEmpty()) {
                        item(key = "albums_header") {
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        val albumList = if (showAll) state.results.albums.take(4) else state.results.albums
                        items(albumList, key = { "res_alb_${it.id}" }) { album ->
                            CollectionListRow(album, onClick = { onPlaylistClick(album) })
                        }
                    }

                    if ((showAll || state.selectedFilter == "Playlists") && state.results.playlists.isNotEmpty()) {
                        item(key = "playlists_header") {
                            Text(
                                text = "Playlists",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        val plList = if (showAll) state.results.playlists.take(4) else state.results.playlists
                        items(plList, key = { "res_pl_${it.id}" }) { pl ->
                            CollectionListRow(pl, onClick = { onPlaylistClick(pl) })
                        }
                    }

                    if ((showAll || state.selectedFilter == "Local") && state.localMatches.isNotEmpty()) {
                        item(key = "local_header") {
                            Text(
                                text = "On this device",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        items(state.localMatches, key = { "res_loc_${it.videoId}" }) { track ->
                            TrackRow(
                                track = track,
                                isPlaying = track.videoId == currentTrackId,
                                onClick = {
                                    dismissKeyboardAndFocus()
                                    onTrackClick(track, state.localMatches, "Local Audio")
                                },
                                onMoreClick = {
                                    dismissKeyboardAndFocus()
                                    onTrackMoreClick(track)
                                },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionListRow(
    playlist: MusicPlaylist,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtwork(
            url = playlist.thumbnailUrl,
            contentDescription = playlist.title,
            modifier = Modifier.size(52.dp),
            cornerRadius = 8.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(if (playlist.isAlbum) "Album" else "Playlist")
                    if (playlist.author.isNotBlank()) append(" • ${playlist.author}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BrowseMoodTile(
    mood: MoodGenreUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.height(64.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(64.dp)
                    .background(Color(mood.stripeColor.toInt())),
            )
            Text(
                text = mood.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
