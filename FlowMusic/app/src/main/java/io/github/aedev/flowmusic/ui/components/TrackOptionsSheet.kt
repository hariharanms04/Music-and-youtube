package io.github.aedev.flowmusic.ui.components

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.local.UserPlaylistUi
import io.github.aedev.flowmusic.data.model.MusicTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsSheet(
    track: MusicTrack,
    isLiked: Boolean,
    isDownloaded: Boolean,
    userPlaylists: List<UserPlaylistUi>,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onCreatePlaylistAndAdd: (String) -> Unit,
    onGoToArtist: ((String) -> Unit)? = null,
    onGoToAlbum: ((String) -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(
                    url = track.listThumbnailUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(10.dp),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            SheetActionItem(
                icon = Icons.Rounded.PlaylistPlay,
                label = "Play next",
                onClick = {
                    onPlayNext()
                    onDismiss()
                },
            )
            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "Add to queue",
                onClick = {
                    onAddToQueue()
                    onDismiss()
                },
            )
            SheetActionItem(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isLiked) "Remove from Liked Songs" else "Like song",
                tintPrimary = isLiked,
                onClick = {
                    onToggleLike()
                    onDismiss()
                },
            )
            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Add to playlist",
                onClick = { showPlaylistPicker = true },
            )
            if (!track.isLocal) {
                SheetActionItem(
                    icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    label = if (isDownloaded) "Remove download" else "Download for offline",
                    tintPrimary = isDownloaded,
                    onClick = {
                        if (isDownloaded) onRemoveDownload() else onDownload()
                        onDismiss()
                    },
                )
            }
            val artistId = track.artists.firstOrNull()?.id ?: track.channelId.takeIf { it.isNotBlank() }
            if (artistId != null && onGoToArtist != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Person,
                    label = "Go to artist",
                    onClick = {
                        onDismiss()
                        onGoToArtist(artistId)
                    },
                )
            }
            val albumId = track.albumId
            if (!albumId.isNullOrBlank() && onGoToAlbum != null) {
                SheetActionItem(
                    icon = Icons.Rounded.Album,
                    label = "Go to album",
                    onClick = {
                        onDismiss()
                        onGoToAlbum(albumId)
                    },
                )
            }
            if (onRemoveFromPlaylist != null) {
                SheetActionItem(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Remove from this playlist",
                    onClick = {
                        onRemoveFromPlaylist()
                        onDismiss()
                    },
                )
            }
            if (!track.isLocal) {
                SheetActionItem(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}\nhttps://music.youtube.com/watch?v=${track.videoId}")
                        }
                        context.startActivity(Intent.createChooser(intent, "Share track"))
                        onDismiss()
                    },
                )
            }
        }
    }

    if (showPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("Add to playlist") },
            text = {
                Column {
                    SheetActionItem(
                        icon = Icons.Rounded.Add,
                        label = "Create new playlist",
                        tintPrimary = true,
                        onClick = {
                            showPlaylistPicker = false
                            showCreatePlaylistDialog = true
                        },
                    )
                    userPlaylists.forEach { pl ->
                        SheetActionItem(
                            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            label = "${pl.playlist.title} (${pl.tracks.size})",
                            onClick = {
                                onAddToPlaylist(pl.playlist.id)
                                showPlaylistPicker = false
                                onDismiss()
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) {
                    Text("Close")
                }
            },
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newPlaylistName.trim()
                        if (name.isNotEmpty()) {
                            onCreatePlaylistAndAdd(name)
                            showCreatePlaylistDialog = false
                            onDismiss()
                        }
                    },
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tintPrimary: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (tintPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
