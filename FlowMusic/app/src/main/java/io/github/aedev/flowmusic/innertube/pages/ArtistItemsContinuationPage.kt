package io.github.aedev.flowmusic.innertube.pages

import io.github.aedev.flowmusic.innertube.models.YTItem

data class ArtistItemsContinuationPage(
    val items: List<YTItem>,
    val continuation: String?,
)
