package io.github.aedev.flowmusic.innertube.models.body

import io.github.aedev.flowmusic.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class ReelBody(
    val context: Context,
    val sequenceParams: String,
)
