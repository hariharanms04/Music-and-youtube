package io.github.aedev.flowmusic.innertube.models.body

import io.github.aedev.flowmusic.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class GetTranscriptBody(
    val context: Context,
    val params: String,
)
