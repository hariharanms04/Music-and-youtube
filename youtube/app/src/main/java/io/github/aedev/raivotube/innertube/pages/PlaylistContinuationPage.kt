package io.github.aedev.raivotube.innertube.pages

import io.github.aedev.raivotube.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
