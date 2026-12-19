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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.raivotube.data.local.ThemeMode
import io.github.aedev.raivotube.data.model.Video
import io.github.aedev.raivotube.player.stream.VideoQualityOption
import io.github.aedev.raivotube.ui.components.CompactVideoRow
import io.github.aedev.raivotube.ui.theme.YouTubeRed
import io.github.aedev.raivotube.ui.viewmodel.PlaylistViewModel
import io.github.aedev.raivotube.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
    playlistId: String,
    viewModel: PlaylistViewModel,
    onBack: () -> Unit,
    onVideoClick: (Video, List<Video>) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(playlistId) {
        viewModel.load(playlistId)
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
            title = { Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = YouTubeRed)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(state.title, style = MaterialTheme.typography.titleLarge)
                        if (state.ownerName.isNotBlank()) {
                            Text(
                                text = "${state.ownerName} • ${state.videos.size} videos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.videos.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { onVideoClick(state.videos.first(), state.videos.drop(1)) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Play All", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                items(state.videos, key = { it.id }) { video ->
                    CompactVideoRow(
                        video = video,
                        onClick = {
                            val idx = state.videos.indexOf(video)
                            onVideoClick(video, if (idx >= 0) state.videos.drop(idx + 1) else emptyList())
                        },
                        trailingContent = if (state.isLocal) {
                            {
                                IconButton(onClick = { viewModel.removeLocalVideo(playlistId, video.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove")
                                }
                            }
                        } else null,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val preferredQuality by viewModel.preferredQuality.collectAsStateWithLifecycle()
    val sponsorBlock by viewModel.sponsorBlockEnabled.collectAsStateWithLifecycle()
    val ryd by viewModel.rydEnabled.collectAsStateWithLifecycle()
    val autoPip by viewModel.autoPipEnabled.collectAsStateWithLifecycle()
    val bgPlay by viewModel.backgroundPlayEnabled.collectAsStateWithLifecycle()
    val captions by viewModel.captionsEnabledByDefault.collectAsStateWithLifecycle()
    val autoplay by viewModel.autoplayNext.collectAsStateWithLifecycle()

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
            title = { Text("Raivo Tube Settings") },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Video & Audio Quality", style = MaterialTheme.typography.titleMedium, color = YouTubeRed, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Preferred Max Resolution (up to 4K 2160p)", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoQualityOption.entries.forEach { q ->
                        val selected = preferredQuality == q
                        Surface(
                            onClick = { viewModel.setPreferredQuality(q) },
                            color = if (selected) YouTubeRed.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(q.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                if (selected) Text("Active", color = YouTubeRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider()
                SettingSwitchRow(
                    title = "SponsorBlock Auto-Skip",
                    subtitle = "Automatically skip sponsors, intros, outros, and promos",
                    checked = sponsorBlock,
                    onCheckedChange = viewModel::setSponsorBlockEnabled,
                )
                SettingSwitchRow(
                    title = "Return YouTube Dislike",
                    subtitle = "Show dislike counts on watch pages",
                    checked = ryd,
                    onCheckedChange = viewModel::setRydEnabled,
                )
                SettingSwitchRow(
                    title = "Picture-in-Picture (PiP)",
                    subtitle = "Auto-enter floating window when leaving while playing",
                    checked = autoPip,
                    onCheckedChange = viewModel::setAutoPipEnabled,
                )
                SettingSwitchRow(
                    title = "Background Playback",
                    subtitle = "Keep audio playing when screen locks or switching apps",
                    checked = bgPlay,
                    onCheckedChange = viewModel::setBackgroundPlayEnabled,
                )
                SettingSwitchRow(
                    title = "Auto-enable Captions",
                    subtitle = "Turn on subtitles automatically when available",
                    checked = captions,
                    onCheckedChange = viewModel::setCaptionsEnabledByDefault,
                )
                SettingSwitchRow(
                    title = "Autoplay Next Video",
                    subtitle = "Automatically play the next Up Next video",
                    checked = autoplay,
                    onCheckedChange = viewModel::setAutoplayNext,
                )
            }

            item {
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                Text("Appearance", style = MaterialTheme.typography.titleMedium, color = YouTubeRed, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        Surface(
                            onClick = { viewModel.setThemeMode(mode) },
                            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.DARK -> "Dark"
                                        ThemeMode.AMOLED -> "AMOLED"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.SYSTEM -> "Auto"
                                    },
                                    color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    TextButton(onClick = viewModel::clearHistory) {
                        Text("Clear Watch History")
                    }
                    TextButton(onClick = viewModel::clearSearchHistory) {
                        Text("Clear Search History")
                    }
                }
                Text(
                    text = "Raivo Tube v1.0.0 • Ad-free 4K YouTube Experience",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
