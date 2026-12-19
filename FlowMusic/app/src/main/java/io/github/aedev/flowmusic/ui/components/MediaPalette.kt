package io.github.aedev.flowmusic.ui.components

import android.graphics.Bitmap
import androidx.collection.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.aedev.flowmusic.ui.theme.ensureContrastOn
import io.github.aedev.flowmusic.ui.theme.tone
import io.github.aedev.flowmusic.ui.theme.withTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class MediaPalette(
    val base: Color,
    val accent: Color,
)

private val paletteCache = LruCache<String, Pair<Color?, Color?>>(64)

@Composable
fun rememberMediaPalette(
    artworkUrl: String?,
): MediaPalette {
    val context = LocalContext.current
    var swatches by remember(artworkUrl) {
        mutableStateOf(artworkUrl?.let { paletteCache.get(it) })
    }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            swatches = null
            return@LaunchedEffect
        }
        paletteCache.get(artworkUrl)?.let {
            swatches = it
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context)
            .data(artworkUrl)
            .allowHardware(false)
            .size(96)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        if (result is SuccessResult) {
            val extracted = withContext(Dispatchers.Default) {
                extractSwatches(result.image.toBitmap())
            }
            paletteCache.put(artworkUrl, extracted)
            swatches = extracted
        } else {
            swatches = null
        }
    }

    val fallbackSurface = MaterialTheme.colorScheme.surface
    val fallbackPrimary = MaterialTheme.colorScheme.primary

    val base by animateColorAsState(
        targetValue = swatches?.first ?: fallbackSurface,
        animationSpec = tween(550),
        label = "playerBaseColor",
    )
    val accent by animateColorAsState(
        targetValue = swatches?.second ?: fallbackPrimary,
        animationSpec = tween(550),
        label = "playerAccentColor",
    )
    return MediaPalette(base = base, accent = accent)
}

private fun extractSwatches(bitmap: Bitmap): Pair<Color?, Color?> {
    val palette = Palette.from(bitmap).maximumColorCount(12).generate()
    val dominant = palette.darkMutedSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch
    val vibrant = palette.lightVibrantSwatch ?: palette.vibrantSwatch ?: palette.dominantSwatch
    val base = dominant?.rgb?.let(::Color)
    val accent = vibrant?.rgb?.let(::Color)
    return base to accent
}

@Composable
fun rememberPlayerColorScheme(
    palette: MediaPalette,
    dynamicEnabled: Boolean,
): ColorScheme {
    val appScheme = MaterialTheme.colorScheme
    return remember(palette, dynamicEnabled, appScheme) {
        if (!dynamicEnabled) {
            appScheme
        } else {
            val surface = palette.base.let { if (it.tone() > 26.0) it.withTone(22.0, maxChroma = 32.0) else it }
            val ink = Color.White
            val accentSeed = palette.accent
            val accent = ensureContrastOn(accentSeed.withTone(80.0), surface, minRatio = 4.5f)
            val onAccent = accentSeed.withTone(20.0)
            val error = ensureContrastOn(appScheme.error.withTone(75.0), surface, minRatio = 4.5f)
            darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = accentSeed.withTone(30.0),
                onPrimaryContainer = accentSeed.withTone(90.0),
                secondary = accent,
                onSecondary = onAccent,
                secondaryContainer = lerp(surface, ink, 0.14f),
                onSecondaryContainer = ink,
                tertiary = accent,
                onTertiary = onAccent,
                surface = surface,
                onSurface = ink,
                background = Color.Black,
                onBackground = ink,
                surfaceVariant = lerp(surface, ink, 0.20f),
                onSurfaceVariant = ink.copy(alpha = 0.74f),
                surfaceContainerLowest = lerp(surface, Color.Black, 0.45f),
                surfaceContainerLow = lerp(surface, ink, 0.05f),
                surfaceContainer = lerp(surface, ink, 0.09f),
                surfaceContainerHigh = lerp(surface, ink, 0.13f),
                surfaceContainerHighest = lerp(surface, ink, 0.18f),
                outline = ink.copy(alpha = 0.35f),
                outlineVariant = ink.copy(alpha = 0.16f),
                error = error,
                onError = appScheme.onError,
            )
        }
    }
}
