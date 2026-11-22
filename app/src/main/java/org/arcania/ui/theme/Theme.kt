package org.arcania.ui.theme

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
import org.arcania.data.ThemePalette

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

/** OLED-friendly variant of a dark scheme: true black with near-black layers keeping the palette's tint. */
private fun ColorScheme.pureBlack(tint: Color): ColorScheme {
    fun n(base: Long, amt: Float) = lerp(Color(base), tint, amt)
    return copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = n(0xFF08080A, 0.04f),
        surfaceContainer = n(0xFF0E0E12, 0.05f),
        surfaceContainerHigh = n(0xFF15151A, 0.06f),
        surfaceContainerHighest = n(0xFF1D1D24, 0.07f),
    )
}

/**
 * A predefined palette: [tint] colours the neutral surfaces, [accentDark]/[accentLight] are the
 * signature accent used when the accent source is "Palette" (or nothing else provides one).
 */
private class Palette(val dark: ColorScheme, val light: ColorScheme, val tint: Color)

private fun buildPalette(tint: Color, accentDark: Color, accentLight: Color, tertiaryDark: Color, tertiaryLight: Color): Palette {
    fun d(base: Long, amt: Float) = lerp(Color(base), tint, amt)
    val dark = DarkBase.copy(
        primary = accentDark,
        secondary = d(0xFFC9C9D2, 0.25f),
        onSecondary = d(0xFF18181C, 0.10f),
        secondaryContainer = d(0xFF29292F, 0.14f),
        onSecondaryContainer = d(0xFFE6E6EC, 0.08f),
        tertiary = tertiaryDark,
        onTertiary = Color(0xFF15120A),
        background = d(0xFF0A0A0C, 0.06f),
        onBackground = d(0xFFF1F1F4, 0.04f),
        surface = d(0xFF0A0A0C, 0.06f),
        onSurface = d(0xFFF1F1F4, 0.04f),
        surfaceVariant = d(0xFF222227, 0.10f),
        onSurfaceVariant = d(0xFFA3A3AD, 0.15f),
        surfaceContainerLowest = d(0xFF060608, 0.04f),
        surfaceContainerLow = d(0xFF111113, 0.07f),
        surfaceContainer = d(0xFF161619, 0.08f),
        surfaceContainerHigh = d(0xFF1D1D21, 0.09f),
        surfaceContainerHighest = d(0xFF26262B, 0.10f),
        outline = d(0xFF3A3A42, 0.12f),
        outlineVariant = d(0xFF2A2A30, 0.10f),
    )
    val light = LightBase.copy(
        primary = accentLight,
        secondary = d(0xFF5D5D68, 0.30f),
        secondaryContainer = d(0xFFE4E4EA, 0.12f),
        onSecondaryContainer = d(0xFF1B1B20, 0.10f),
        tertiary = tertiaryLight,
        onTertiary = Color.White,
        background = d(0xFFF8F8FA, 0.04f),
        onBackground = d(0xFF151519, 0.05f),
        surface = d(0xFFF8F8FA, 0.04f),
        onSurface = d(0xFF151519, 0.05f),
        surfaceVariant = d(0xFFE7E7EC, 0.08f),
        onSurfaceVariant = d(0xFF5E5E68, 0.15f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = d(0xFFF3F3F6, 0.05f),
        surfaceContainer = d(0xFFEEEEF2, 0.06f),
        surfaceContainerHigh = d(0xFFE8E8EC, 0.07f),
        surfaceContainerHighest = d(0xFFE2E2E8, 0.08f),
        outline = d(0xFFC8C8D0, 0.10f),
        outlineVariant = d(0xFFDDDDE3, 0.08f),
    )
    return Palette(dark, light, tint)
}

private val Palettes: Map<ThemePalette, Palette> = mapOf(
    // The original look: violet on blue-black.
    ThemePalette.ARCANIA to Palette(
        DarkBase.copy(tertiary = Color(0xFFFFB86B)), LightBase.copy(tertiary = Color(0xFFB86100)), Color(0xFF5B3FE0),
    ),
    // Deep navy with a bright cyan accent and coral highlights.
    ThemePalette.OCEAN to buildPalette(
        tint = Color(0xFF1E6FD9), accentDark = Color(0xFF4CC9F0), accentLight = Color(0xFF0B6E99),
        tertiaryDark = Color(0xFFFF8F7A), tertiaryLight = Color(0xFFC4472F),
    ),
    // Moss-tinted greys with an emerald accent and golden highlights.
    ThemePalette.FOREST to buildPalette(
        tint = Color(0xFF2F8F5B), accentDark = Color(0xFF5FD39A), accentLight = Color(0xFF1C7A4A),
        tertiaryDark = Color(0xFFE6C36A), tertiaryLight = Color(0xFF8C6A00),
    ),
    // Warm espresso browns with an amber/orange accent and teal highlights.
    ThemePalette.EMBER to buildPalette(
        tint = Color(0xFFB4561E), accentDark = Color(0xFFFFA45C), accentLight = Color(0xFFB4501A),
        tertiaryDark = Color(0xFF6FD1C4), tertiaryLight = Color(0xFF00796B),
    ),
    // Plum-tinted darks with a soft pink accent and lavender highlights.
    ThemePalette.SAKURA to buildPalette(
        tint = Color(0xFFB03A78), accentDark = Color(0xFFFF8FBF), accentLight = Color(0xFFB8306E),
        tertiaryDark = Color(0xFFB9A6FF), tertiaryLight = Color(0xFF6A4FC8),
    ),
)

/** Colours used by the palette picker preview: background, surface container and accent. */
data class PalettePreview(val background: Color, val container: Color, val accent: Color, val tertiary: Color)

fun palettePreview(palette: ThemePalette, dark: Boolean, pureBlack: Boolean = false): PalettePreview {
    val p = Palettes.getValue(palette)
    val s = if (dark) (if (pureBlack) p.dark.pureBlack(p.tint) else p.dark) else p.light
    return PalettePreview(s.background, s.surfaceContainerHigh, s.primary, s.tertiary)
}

val LocalPalette = staticCompositionLocalOf { ThemePalette.ARCANIA }

/** Accent presets offered in Settings. */
val AccentPresets = listOf(
    0xFF8B6DFF, 0xFF4F8DFD, 0xFF22B8CF, 0xFF20C997, 0xFF84CC16,
    0xFFF59E0B, 0xFFF97316, 0xFFEF4444, 0xFFEC4899, 0xFFA855F7,
).map { it.toInt() }

@Composable
fun ArcaniaTheme(
    dark: Boolean,
    accent: Color? = null,
    pureBlack: Boolean = false,
    palette: ThemePalette = LocalPalette.current,
    content: @Composable () -> Unit,
) {
    val p = Palettes.getValue(palette)
    val base = if (dark) (if (pureBlack) p.dark.pureBlack(p.tint) else p.dark) else p.light
    val target = accent?.let { tuneAccent(it, dark) } ?: base.primary
    val animated by animateColorAsState(target, tween(700), label = "accent")
    CompositionLocalProvider(LocalIsDark provides dark, LocalPureBlack provides pureBlack, LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = base.withAccent(animated, dark),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
