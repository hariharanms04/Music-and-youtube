package io.github.aedev.flowmusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    iconSize: Dp = 24.dp,
) {
    val context = LocalContext.current
    var showFallback by remember(url) { mutableStateOf(url.isNullOrBlank()) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (showFallback) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
        if (!url.isNullOrBlank()) {
            val request = remember(url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(150)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { showFallback = false },
                onError = { showFallback = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtistAvatar(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    scalloped: Boolean = true,
) {
    val shape = if (scalloped) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(50)
    ArtworkImage(
        url = url,
        contentDescription = contentDescription,
        modifier = modifier,
        shape = shape,
        fallbackIcon = Icons.Rounded.Person,
        iconSize = 32.dp,
    )
}

@Composable
fun AlbumArtwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    ArtworkImage(
        url = url,
        contentDescription = contentDescription,
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        fallbackIcon = Icons.Rounded.Album,
        iconSize = 32.dp,
    )
}
