package io.github.aedev.flowmusic.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.aedev.flowmusic.data.local.AppThemeMode

private val SpotifyGreen = Color(0xFF1DB954)
private val SpotifyGreenBright = Color(0xFF1ED760)
private val FlowCoral = Color(0xFFFF8F73)
private val FlowCoralDark = Color(0xFF641504)

private fun spotifyDarkScheme(): ColorScheme =
    darkColorScheme(
        primary = SpotifyGreenBright,
        onPrimary = Color(0xFF04210E),
        primaryContainer = Color(0xFF144B27),
        onPrimaryContainer = Color(0xFF9BF6B5),
        secondary = Color(0xFFB4CCB9),
        onSecondary = Color(0xFF1E3526),
        secondaryContainer = Color(0xFF232825),
        onSecondaryContainer = Color(0xFFE7ECE9),
        tertiary = Color(0xFFA2CED9),
        onTertiary = Color(0xFF033640),
        background = Color(0xFF0E100F),
        onBackground = Color(0xFFF2F4F3),
        surface = Color(0xFF0E100F),
        onSurface = Color(0xFFF2F4F3),
        surfaceVariant = Color(0xFF232725),
        onSurfaceVariant = Color(0xFFA7B0AA),
        surfaceContainerLowest = Color(0xFF080909),
        surfaceContainerLow = Color(0xFF141715),
        surfaceContainer = Color(0xFF1A1E1C),
        surfaceContainerHigh = Color(0xFF222724),
        surfaceContainerHighest = Color(0xFF2B312E),
        outline = Color(0xFF49524D),
        outlineVariant = Color(0xFF282E2B),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )

private fun flowDarkScheme(): ColorScheme =
    darkColorScheme(
        primary = FlowCoral,
        onPrimary = FlowCoralDark,
        primaryContainer = Color(0xFF561D11),
        onPrimaryContainer = Color(0xFFFFDAD2),
        secondary = Color(0xFFE7BDB3),
        onSecondary = Color(0xFF442923),
        secondaryContainer = Color(0xFF252A29),
        onSecondaryContainer = Color(0xFFF2E8E5),
        background = Color(0xFF0D0F0E),
        onBackground = Color(0xFFF4F4F4),
        surface = Color(0xFF0D0F0E),
        onSurface = Color(0xFFF4F4F4),
        surfaceVariant = Color(0xFF232726),
        onSurfaceVariant = Color(0xFFACB2AF),
        surfaceContainerLowest = Color(0xFF070808),
        surfaceContainerLow = Color(0xFF141716),
        surfaceContainer = Color(0xFF1B1F1E),
        surfaceContainerHigh = Color(0xFF232827),
        surfaceContainerHighest = Color(0xFF2C3230),
        outline = Color(0xFF4C5350),
        outlineVariant = Color(0xFF292E2C),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )

private fun amoledBlackScheme(): ColorScheme =
    spotifyDarkScheme().copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0C0E0D),
        surfaceContainer = Color(0xFF141715),
        surfaceContainerHigh = Color(0xFF1C201E),
        surfaceContainerHighest = Color(0xFF242927),
    )

private fun emeraldDarkScheme(): ColorScheme =
    darkColorScheme(
        primary = Color(0xFF5CE09B),
        onPrimary = Color(0xFF00391F),
        primaryContainer = Color(0xFF00522F),
        onPrimaryContainer = Color(0xFF7AFDB7),
        secondary = Color(0xFFB6CCB9),
        onSecondary = Color(0xFF213527),
        secondaryContainer = Color(0xFF1E2D24),
        onSecondaryContainer = Color(0xFFD2E8D5),
        background = Color(0xFF09130E),
        onBackground = Color(0xFFE4EDE7),
        surface = Color(0xFF09130E),
        onSurface = Color(0xFFE4EDE7),
        surfaceVariant = Color(0xFF1B2B22),
        onSurfaceVariant = Color(0xFF9EB5A6),
        surfaceContainerLowest = Color(0xFF050B08),
        surfaceContainerLow = Color(0xFF101C15),
        surfaceContainer = Color(0xFF15241B),
        surfaceContainerHigh = Color(0xFF1D2E24),
        surfaceContainerHighest = Color(0xFF26382E),
        outline = Color(0xFF435A4C),
        outlineVariant = Color(0xFF233329),
    )

private fun oceanDarkScheme(): ColorScheme =
    darkColorScheme(
        primary = Color(0xFF7DD0FF),
        onPrimary = Color(0xFF00344B),
        primaryContainer = Color(0xFF004C6C),
        onPrimaryContainer = Color(0xFFC5E7FF),
        secondary = Color(0xFFB5C9D8),
        onSecondary = Color(0xFF20333F),
        secondaryContainer = Color(0xFF1D2933),
        onSecondaryContainer = Color(0xFFD1E5F5),
        background = Color(0xFF0B1117),
        onBackground = Color(0xFFE5ECF2),
        surface = Color(0xFF0B1117),
        onSurface = Color(0xFFE5ECF2),
        surfaceVariant = Color(0xFF1D2832),
        onSurfaceVariant = Color(0xFF9EB0BF),
        surfaceContainerLowest = Color(0xFF070B0F),
        surfaceContainerLow = Color(0xFF111921),
        surfaceContainer = Color(0xFF16202A),
        surfaceContainerHigh = Color(0xFF1E2936),
        surfaceContainerHighest = Color(0xFF273443),
        outline = Color(0xFF465768),
        outlineVariant = Color(0xFF26323F),
    )

private fun lightScheme(): ColorScheme =
    lightColorScheme(
        primary = Color(0xFF148A3E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC7F7D2),
        onPrimaryContainer = Color(0xFF04210E),
        secondary = Color(0xFF4C6353),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFCEE9D4),
        onSecondaryContainer = Color(0xFF092013),
        background = Color(0xFFF7F9F7),
        onBackground = Color(0xFF171D19),
        surface = Color(0xFFF7F9F7),
        onSurface = Color(0xFF171D19),
        surfaceVariant = Color(0xFFDCE5DD),
        onSurfaceVariant = Color(0xFF404943),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF1F4F1),
        surfaceContainer = Color(0xFFEBEFEB),
        surfaceContainerHigh = Color(0xFFE5EAE6),
        surfaceContainerHighest = Color(0xFFDFE4E0),
        outline = Color(0xFF707972),
        outlineVariant = Color(0xFFC0C9C1),
    )

fun colorSchemeFor(mode: AppThemeMode): ColorScheme =
    when (mode) {
        AppThemeMode.SPOTIFY_DARK -> spotifyDarkScheme()
        AppThemeMode.FLOW_DARK -> flowDarkScheme()
        AppThemeMode.AMOLED_BLACK -> amoledBlackScheme()
        AppThemeMode.EMERALD_DARK -> emeraldDarkScheme()
        AppThemeMode.OCEAN_DARK -> oceanDarkScheme()
        AppThemeMode.LIGHT -> lightScheme()
    }

private val FlowMusicTypography =
    Typography(
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FlowMusicTheme(
    themeMode: AppThemeMode = AppThemeMode.SPOTIFY_DARK,
    content: @Composable () -> Unit,
) {
    val scheme = remember(themeMode) { colorSchemeFor(themeMode) }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = FlowMusicTypography,
        content = content,
    )
}
