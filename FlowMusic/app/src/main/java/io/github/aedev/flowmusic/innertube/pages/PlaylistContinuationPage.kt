package io.github.aedev.flowmusic.innertube.pages

import io.github.aedev.flowmusic.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
