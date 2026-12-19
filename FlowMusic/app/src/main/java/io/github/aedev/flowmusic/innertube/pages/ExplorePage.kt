package io.github.aedev.flowmusic.innertube.pages

import io.github.aedev.flowmusic.innertube.models.AlbumItem

data class ExplorePage(
    val newReleaseAlbums: List<AlbumItem>,
    val moodAndGenres: List<MoodAndGenres.Item>,
)
