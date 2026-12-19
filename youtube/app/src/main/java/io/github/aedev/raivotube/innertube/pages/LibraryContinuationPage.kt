package io.github.aedev.raivotube.innertube.pages

import io.github.aedev.raivotube.innertube.models.YTItem

data class LibraryContinuationPage(
    val items: List<YTItem>,
    val continuation: String?,
)
