package io.github.aedev.raivotube.innertube.models.body

import io.github.aedev.raivotube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class VisitorIdBody(
    val context: Context,
)
