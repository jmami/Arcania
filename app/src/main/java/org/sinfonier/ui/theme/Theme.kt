package org.sinfonier.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils

val Brand = Color(0xFF8B6DFF)

private val DarkBase = darkColorScheme(
    primary = Brand,
    onPrimary = Color(0xFF14092E),
    primaryContainer = Color(0xFF2E2360),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFC9C3DC),
    onSecondary = Color(0xFF1B1726),
    secondaryContainer = Color(0xFF2A2833),
    onSecondaryContainer = Color(0xFFE7E3F2),
    background = Color(0xFF0B0B10),
    onBackground = Color(0xFFF1F0F6),
    surface = Color(0xFF0B0B10),
    onSurface = Color(0xFFF1F0F6),
    surfaceVariant = Color(0xFF22222B),
    onSurfaceVariant = Color(0xFFA3A2B2),
    surfaceContainerLowest = Color(0xFF07070A),
    surfaceContainerLow = Color(0xFF111117),
    surfaceContainer = Color(0xFF16161D),
    surfaceContainerHigh = Color(0xFF1D1D26),
    surfaceContainerHighest = Color(0xFF262630),
    outline = Color(0xFF3A3A46),
    outlineVariant = Color(0xFF2A2A33),
    error = Color(0xFFFF8A80),
)

private val LightBase = lightColorScheme(
    primary = Color(0xFF5B3FE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF1C0B5C),
    secondary = Color(0xFF5D5970),
    secondaryContainer = Color(0xFFE6E2F2),
    onSecondaryContainer = Color(0xFF1C1A27),
    background = Color(0xFFF8F7FB),
    onBackground = Color(0xFF15141B),
    surface = Color(0xFFF8F7FB),
    onSurface = Color(0xFF15141B),
    surfaceVariant = Color(0xFFE7E5EE),
    onSurfaceVariant = Color(0xFF5E5C6C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F1F8),
    surfaceContainer = Color(0xFFEEECF4),
    surfaceContainerHigh = Color(0xFFE8E6EF),
    surfaceContainerHighest = Color(0xFFE2E0EA),
    outline = Color(0xFFC9C6D4),
    outlineVariant = Color(0xFFDDDAE5),
)

/** Bends an arbitrary artwork colour into something readable on the current background. */
fun tuneAccent(color: Color, dark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.35f, 0.85f)
    hsl[2] = if (dark) hsl[2].coerceIn(0.62f, 0.78f) else hsl[2].coerceIn(0.30f, 0.45f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.onColor(): Color = if (luminance() > 0.45f) Color(0xFF111015) else Color.White

private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val container = lerp(if (dark) background else Color.White, accent, if (dark) 0.28f else 0.22f)
    return copy(
        primary = accent,
        onPrimary = accent.onColor(),
        primaryContainer = container,
        onPrimaryContainer = if (dark) lerp(accent, Color.White, 0.7f) else lerp(accent, Color.Black, 0.6f),
        secondaryContainer = lerp(surfaceContainerHigh, accent, 0.16f),
        surfaceTint = accent,
    )
}

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Whether the app is currently rendered in dark mode (used by nested accent themes). */
val LocalIsDark = staticCompositionLocalOf { true }
val LocalPureBlack = staticCompositionLocalOf { false }

val LyricsStyle = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)

/** OLED-friendly variant of the dark scheme: true black with near-black layers. */
private val PureBlack = DarkBase.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF08080A),
    surfaceContainer = Color(0xFF0E0E12),
    surfaceContainerHigh = Color(0xFF15151A),
    surfaceContainerHighest = Color(0xFF1D1D24),
)

/** Accent presets offered in Settings. */
val AccentPresets = listOf(
    0xFF8B6DFF, 0xFF4F8DFD, 0xFF22B8CF, 0xFF20C997, 0xFF84CC16,
    0xFFF59E0B, 0xFFF97316, 0xFFEF4444, 0xFFEC4899, 0xFFA855F7,
).map { it.toInt() }

@Composable
fun SinfonierTheme(
    dark: Boolean,
    accent: Color? = null,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val base = if (dark) (if (pureBlack) PureBlack else DarkBase) else LightBase
    val target = accent?.let { tuneAccent(it, dark) } ?: base.primary
    val animated by animateColorAsState(target, tween(700), label = "accent")
    CompositionLocalProvider(LocalIsDark provides dark, LocalPureBlack provides pureBlack) {
        MaterialTheme(
            colorScheme = base.withAccent(animated, dark),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
