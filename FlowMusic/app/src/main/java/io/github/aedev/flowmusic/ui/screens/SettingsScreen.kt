package io.github.aedev.flowmusic.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flowmusic.data.local.AppThemeMode
import io.github.aedev.flowmusic.player.stream.AudioQuality
import io.github.aedev.flowmusic.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val endlessRadio by viewModel.endlessRadio.collectAsState()
    val loudnessNormalization by viewModel.loudnessNormalization.collectAsState()
    val dynamicPlayerTheme by viewModel.dynamicPlayerTheme.collectAsState()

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
                text = "Settings",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomContentPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppThemeMode.entries) { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.displayName) },
                            )
                        }
                    }
                    SwitchSettingRow(
                        title = "Dynamic player artwork theme",
                        subtitle = "Tint the Now Playing screen using the current album art",
                        checked = dynamicPlayerTheme,
                        onCheckedChange = viewModel::setDynamicPlayerTheme,
                    )
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }

            item(key = "playback") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio quality", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQuality.entries.forEach { q ->
                            FilterChip(
                                selected = audioQuality == q,
                                onClick = { viewModel.setAudioQuality(q) },
                                label = { Text(q.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    SwitchSettingRow(
                        title = "Endless radio",
                        subtitle = "Automatically queue similar tracks when your queue ends",
                        checked = endlessRadio,
                        onCheckedChange = viewModel::setEndlessRadio,
                    )
                    SwitchSettingRow(
                        title = "Loudness normalization",
                        subtitle = "Balance track volume automatically across songs",
                        checked = loudnessNormalization,
                        onCheckedChange = viewModel::setLoudnessNormalization,
                    )
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }

            item(key = "storage") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Storage & history", style = MaterialTheme.typography.titleMedium)
                    ActionSettingTile(
                        title = "Clear audio stream cache",
                        subtitle = "Free up temporary cached stream segments",
                        onClick = viewModel::clearStreamCache,
                    )
                    ActionSettingTile(
                        title = "Clear listening history",
                        subtitle = "Remove your recently played tracks list",
                        onClick = viewModel::clearListeningHistory,
                    )
                    ActionSettingTile(
                        title = "Clear search history",
                        subtitle = "Remove recent search queries",
                        onClick = viewModel::clearSearchHistory,
                    )
                }
            }

            item(key = "about") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Raivo Music • Independent Music Player",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ActionSettingTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
