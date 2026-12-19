package io.github.aedev.raivotube.innertube.models.response

import io.github.aedev.raivotube.innertube.models.NavigationEndpoint
import kotlinx.serialization.Serializable

@Serializable
data class ResolveUrlResponse(
    val endpoint: NavigationEndpoint? = null,
)
