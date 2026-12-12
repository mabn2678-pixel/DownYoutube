package com.mohamed.mediaforge.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ============================================================================
// Palette 1 (Default): Rose Lavender & Burgundy
// ============================================================================
val RoseLightBackground = Color(0xFFFDF6F8)
val RoseLightSurfaceContainer = Color(0xFFF3EFFA)
val RoseLightPrimary = Color(0xFF881337)
val RoseLightSecondary = Color(0xFF9D174D)
val RoseLightOnBackground = Color(0xFF1F161A)

val RoseDarkBackground = Color(0xFF120E14)
val RoseDarkSurfaceContainer = Color(0xFF1C1621)
val RoseDarkPrimary = Color(0xFFE11D48)
val RoseDarkSecondary = Color(0xFFF48FB1)

val IndigoLightPrimary = Color(0xFF312E81)
val IndigoLightSecondary = Color(0xFF0F766E)
val EmeraldLightPrimary = Color(0xFF065F46)
val EmeraldLightSecondary = Color(0xFFB45309)

val RoseLavenderLightScheme = lightColorScheme(
    primary = RoseLightPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E0018),
    secondary = RoseLightSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF9D8E6),
    onSecondaryContainer = Color(0xFF3B0720),
    tertiary = Color(0xFF6B4C7A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF1DCFF),
    onTertiaryContainer = Color(0xFF280F37),
    background = RoseLightBackground,
    onBackground = RoseLightOnBackground,
    surface = RoseLightBackground,
    onSurface = RoseLightOnBackground,
    surfaceVariant = Color(0xFFEDE2EC),
    onSurfaceVariant = Color(0xFF53434A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F2F9),
    surfaceContainer = RoseLightSurfaceContainer,
    surfaceContainerHigh = Color(0xFFECE5F6),
    surfaceContainerHighest = Color(0xFFE4DBF0),
    outline = Color(0xFF85727B),
    outlineVariant = Color(0xFFD8C2CB),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val RoseLavenderDarkScheme = darkColorScheme(
    primary = RoseDarkPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF5A0A24),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = RoseDarkSecondary,
    onSecondary = Color(0xFF420A22),
    secondaryContainer = Color(0xFF4E1B33),
    onSecondaryContainer = Color(0xFFFFD8E6),
    tertiary = Color(0xFFD3B4E8),
    onTertiary = Color(0xFF381E49),
    tertiaryContainer = Color(0xFF503562),
    onTertiaryContainer = Color(0xFFF1DCFF),
    background = RoseDarkBackground,
    onBackground = Color(0xFFF6ECF0),
    surface = RoseDarkBackground,
    onSurface = Color(0xFFF6ECF0),
    surfaceVariant = Color(0xFF2C2232),
    onSurfaceVariant = Color(0xFFCBB9C3),
    surfaceContainerLowest = Color(0xFF0C090E),
    surfaceContainerLow = Color(0xFF17121B),
    surfaceContainer = RoseDarkSurfaceContainer,
    surfaceContainerHigh = Color(0xFF251D2B),
    surfaceContainerHighest = Color(0xFF312739),
    outline = Color(0xFF94828C),
    outlineVariant = Color(0xFF4B3D46),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

// ============================================================================
// Palette 2: Midnight Indigo & Teal
// ============================================================================
val MidnightIndigoLightScheme = lightColorScheme(
    primary = Color(0xFF312E81),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF082F49),
    background = Color(0xFFF4F6FC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFF4F6FC),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE2E8F5),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF1FA),
    surfaceContainer = Color(0xFFE6ECF8),
    surfaceContainerHigh = Color(0xFFDCE4F5),
    surfaceContainerHighest = Color(0xFFD1DCF0),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val MidnightIndigoDarkScheme = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF171446),
    primaryContainer = Color(0xFF2B2A6B),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF082F49),
    tertiaryContainer = Color(0xFF0C4A6E),
    onTertiaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0B101D),
    onBackground = Color(0xFFEEF2FF),
    surface = Color(0xFF0B101D),
    onSurface = Color(0xFFEEF2FF),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF070B14),
    surfaceContainerLow = Color(0xFF101727),
    surfaceContainer = Color(0xFF151E32),
    surfaceContainerHigh = Color(0xFF1E2942),
    surfaceContainerHighest = Color(0xFF283554),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF991B1B),
    onErrorContainer = Color(0xFFFEE2E2)
)

// ============================================================================
// Palette 3: Deep Emerald & Amber
// ============================================================================
val DeepEmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF065F46),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFFB45309),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF042F2E),
    background = Color(0xFFF2FAF7),
    onBackground = Color(0xFF0F201A),
    surface = Color(0xFFF2FAF7),
    onSurface = Color(0xFF0F201A),
    surfaceVariant = Color(0xFFDFEFE8),
    onSurfaceVariant = Color(0xFF3F594F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEAF6F1),
    surfaceContainer = Color(0xFFE2F1EB),
    surfaceContainerHigh = Color(0xFFD7EAE2),
    surfaceContainerHighest = Color(0xFFCCE3D9),
    outline = Color(0xFF627E73),
    outlineVariant = Color(0xFFBCD5CA),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val DeepEmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF78350F),
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF042F2E),
    tertiaryContainer = Color(0xFF115E59),
    onTertiaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF0A1411),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF0A1411),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1B2E27),
    onSurfaceVariant = Color(0xFFA2C4B7),
    surfaceContainerLowest = Color(0xFF060D0B),
    surfaceContainerLow = Color(0xFF0F1C18),
    surfaceContainer = Color(0xFF13231D),
    surfaceContainerHigh = Color(0xFF1C3028),
    surfaceContainerHighest = Color(0xFF253E34),
    outline = Color(0xFF6C8F82),
    outlineVariant = Color(0xFF2F4C41),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF991B1B),
    onErrorContainer = Color(0xFFFEE2E2)
)

fun ColorScheme.toAmoledPureBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A080C),
    surfaceContainer = Color(0xFF120F16),
    surfaceContainerHigh = Color(0xFF1C1621),
    surfaceContainerHighest = Color(0xFF261F2D)
)

data class PalettePreviewColors(
    val primary: Color,
    val secondary: Color,
    val surface: Color
)

fun ColorPalette.previewSwatches(isDark: Boolean): PalettePreviewColors = when (this) {
    ColorPalette.ROSE_LAVENDER -> if (isDark) {
        PalettePreviewColors(RoseDarkPrimary, RoseDarkSecondary, RoseDarkSurfaceContainer)
    } else {
        PalettePreviewColors(RoseLightPrimary, RoseLightSecondary, RoseLightSurfaceContainer)
    }
    ColorPalette.MIDNIGHT_INDIGO -> if (isDark) {
        PalettePreviewColors(Color(0xFF818CF8), Color(0xFF2DD4BF), Color(0xFF151E32))
    } else {
        PalettePreviewColors(Color(0xFF312E81), Color(0xFF0F766E), Color(0xFFE6ECF8))
    }
    ColorPalette.DEEP_EMERALD -> if (isDark) {
        PalettePreviewColors(Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFF13231D))
    } else {
        PalettePreviewColors(Color(0xFF065F46), Color(0xFFB45309), Color(0xFFE2F1EB))
    }
}
