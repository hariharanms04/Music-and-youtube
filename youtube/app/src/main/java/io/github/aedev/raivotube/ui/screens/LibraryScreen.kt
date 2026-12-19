package io.github.aedev.raivotube.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.ui.components.CompactVideoRow
import io.github.aedev.raivotube.ui.components.VideoThumbnailBox
import io.github.aedev.raivotube.ui.viewmodel.LibraryViewModel
import io.github.aedev.raivotube.utils.formatDuration

private enum class LibraryFilterTab(val label: String) {
    OVERVIEW("Overview"),
    HISTORY("History"),
    WATCH_LATER("Watch Later"),
    LIKED("Liked"),
    DOWNLOADS("Downloads"),
    LOCAL("Device Videos"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onVideoClick: (Video, List<Video>) -> Unit,
    onLocalVideoClick: (Uri, String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val history by viewModel.watchHistory.collectAsStateWithLifecycle()
    val watchLater by viewModel.watchLater.collectAsStateWithLifecycle()
    val liked by viewModel.likedVideos.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val localVideos by viewModel.localVideos.collectAsStateWithLifecycle()
    val hasLocalPerm by viewModel.hasLocalPermission.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(LibraryFilterTab.OVERVIEW) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.refreshLocalVideos()
    }

    val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            actions = {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            },
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LibraryFilterTab.entries) { tab ->
                val selected = selectedTab == tab
                Surface(
                    onClick = {
                        selectedTab = tab
                        if (tab == LibraryFilterTab.LOCAL) viewModel.refreshLocalVideos()
                    },
                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            when (selectedTab) {
                LibraryFilterTab.OVERVIEW -> {
                    if (history.isNotEmpty()) {
                        item(key = "history_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { selectedTab = LibraryFilterTab.HISTORY }) {
                                    Text("View all")
                                }
                            }
                        }
                        item(key = "history_strip") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(history.take(12), key = { "h_${it.id}" }) { entity ->
                                    val domain = entity.toDomain()
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clickable { onVideoClick(domain, history.map { it.toDomain() }) },
                                    ) {
                                        VideoThumbnailBox(
                                            videoId = domain.id,
                                            thumbnailUrl = domain.thumbnailUrl,
                                            durationSeconds = domain.duration,
                                            cornerRadius = 10.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            text = domain.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    item(key = "quick_buckets") {
                        LibraryBucketRow(
                            icon = Icons.Filled.History,
                            title = "Watch History",
                            subtitle = "${history.size} videos",
                            onClick = { selectedTab = LibraryFilterTab.HISTORY },
                        )
                        LibraryBucketRow(
                            icon = Icons.Filled.Bookmark,
                            title = "Watch Later",
                            subtitle = "${watchLater.size} videos",
                            onClick = { selectedTab = LibraryFilterTab.WATCH_LATER },
                        )
                        LibraryBucketRow(
                            icon = Icons.Filled.ThumbUp,
                            title = "Liked Videos",
                            subtitle = "${liked.size} videos",
                            onClick = { selectedTab = LibraryFilterTab.LIKED },
                        )
                        LibraryBucketRow(
                            icon = Icons.Filled.DownloadDone,
                            title = "Offline Downloads",
                            subtitle = "${downloads.size} saved",
                            onClick = { selectedTab = LibraryFilterTab.DOWNLOADS },
                        )
                        LibraryBucketRow(
                            icon = Icons.Filled.FolderOpen,
                            title = "Local Device Videos",
                            subtitle = if (hasLocalPerm) "${localVideos.size} device videos" else "Tap to grant permission",
                            onClick = {
                                if (!hasLocalPerm) {
                                    permLauncher.launch(mediaPermission)
                                }
                                selectedTab = LibraryFilterTab.LOCAL
                            },
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    item(key = "playlists_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Playlists", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showCreatePlaylist = true }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                    }

                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlaylistClick(pl.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlaylistPlay,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = pl.title,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { viewModel.deletePlaylist(pl.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                LibraryFilterTab.HISTORY -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Watch History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (history.isNotEmpty()) {
                                TextButton(onClick = viewModel::clearHistory) { Text("Clear all") }
                            }
                        }
                    }
                    items(history, key = { it.id }) { entity ->
                        val domain = entity.toDomain()
                        CompactVideoRow(
                            video = domain,
                            onClick = { onVideoClick(domain, history.map { it.toDomain() }) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.removeFromHistory(domain.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove")
                                }
                            },
                        )
                    }
                }

                LibraryFilterTab.WATCH_LATER -> {
                    items(watchLater, key = { it.id }) { entity ->
                        val domain = entity.toDomain()
                        CompactVideoRow(
                            video = domain,
                            onClick = { onVideoClick(domain, watchLater.map { it.toDomain() }) },
                        )
                    }
                }

                LibraryFilterTab.LIKED -> {
                    items(liked, key = { it.id }) { entity ->
                        val domain = entity.toDomain()
                        CompactVideoRow(
                            video = domain,
                            onClick = { onVideoClick(domain, liked.map { it.toDomain() }) },
                        )
                    }
                }

                LibraryFilterTab.DOWNLOADS -> {
                    items(downloads, key = { it.id }) { entity ->
                        val domain = entity.toDomain()
                        CompactVideoRow(
                            video = domain,
                            onClick = { onVideoClick(domain, downloads.map { it.toDomain() }) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.deleteDownload(domain.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete download")
                                }
                            },
                        )
                    }
                }

                LibraryFilterTab.LOCAL -> {
                    if (!hasLocalPerm) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("Allow video storage permission to browse offline device videos.")
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { permLauncher.launch(mediaPermission) }) {
                                    Text("Grant Permission")
                                }
                            }
                        }
                    } else if (localVideos.isEmpty()) {
                        item {
                            Text(
                                text = "No local videos found on device.",
                                modifier = Modifier.padding(24.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(localVideos, key = { it.id }) { local ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onLocalVideoClick(local.uri, local.title) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VideoFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(local.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val mb = local.sizeBytes / (1024.0 * 1024.0)
                                    Text(
                                        text = listOfNotNull(
                                            formatDuration(local.durationSeconds).takeIf { local.durationSeconds > 0 },
                                            String.format("%.1f MB", mb),
                                            local.folderName.takeIf { it.isNotBlank() },
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Playlist title") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank()) viewModel.createPlaylist(title)
                        showCreatePlaylist = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LibraryBucketRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
