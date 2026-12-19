package io.github.aedev.flowmusic.innertube.models.response

import io.github.aedev.flowmusic.innertube.models.NavigationEndpoint
import kotlinx.serialization.Serializable

@Serializable
data class ResolveUrlResponse(
    val endpoint: NavigationEndpoint? = null,
)
