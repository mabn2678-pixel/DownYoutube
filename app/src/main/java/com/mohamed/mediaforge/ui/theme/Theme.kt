package com.mohamed.mediaforge.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.mohamed.mediaforge.ui.locale.LocaleManager

val LocalThemeSettings = staticCompositionLocalOf { ThemeSettings() }

val MediaForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
private fun animateColor(target: Color): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "MediaForgeColorTransition"
    )
    return animated
}

@Composable
private fun ColorScheme.animate(): ColorScheme = copy(
    primary = animateColor(primary),
    onPrimary = animateColor(onPrimary),
    primaryContainer = animateColor(primaryContainer),
    onPrimaryContainer = animateColor(onPrimaryContainer),
    secondary = animateColor(secondary),
    onSecondary = animateColor(onSecondary),
    secondaryContainer = animateColor(secondaryContainer),
    onSecondaryContainer = animateColor(onSecondaryContainer),
    tertiary = animateColor(tertiary),
    onTertiary = animateColor(onTertiary),
    tertiaryContainer = animateColor(tertiaryContainer),
    onTertiaryContainer = animateColor(onTertiaryContainer),
    background = animateColor(background),
    onBackground = animateColor(onBackground),
    surface = animateColor(surface),
    onSurface = animateColor(onSurface),
    surfaceVariant = animateColor(surfaceVariant),
    onSurfaceVariant = animateColor(onSurfaceVariant),
    surfaceContainerLowest = animateColor(surfaceContainerLowest),
    surfaceContainerLow = animateColor(surfaceContainerLow),
    surfaceContainer = animateColor(surfaceContainer),
    surfaceContainerHigh = animateColor(surfaceContainerHigh),
    surfaceContainerHighest = animateColor(surfaceContainerHighest),
    outline = animateColor(outline),
    outlineVariant = animateColor(outlineVariant),
    error = animateColor(error),
    onError = animateColor(onError),
    errorContainer = animateColor(errorContainer),
    onErrorContainer = animateColor(onErrorContainer)
)

@Composable
fun MediaForgeTheme(
    settings: ThemeSettings = ThemeSettings(),
    updateSystemBars: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val targetScheme = remember(settings.colorPalette, settings.themeMode, useDark) {
        val base = when (settings.colorPalette) {
            ColorPalette.ROSE_LAVENDER ->
                if (useDark) RoseLavenderDarkScheme else RoseLavenderLightScheme
            ColorPalette.MIDNIGHT_INDIGO ->
                if (useDark) MidnightIndigoDarkScheme else MidnightIndigoLightScheme
            ColorPalette.DEEP_EMERALD ->
                if (useDark) DeepEmeraldDarkScheme else DeepEmeraldLightScheme
        }
        if (settings.themeMode == ThemeMode.AMOLED) base.toAmoledPureBlack() else base
    }

    val animatedColorScheme = targetScheme.animate()
    val typography = remember(settings.language, settings.arabicFontOption, settings.fontScaleOption) {
        buildMediaForgeTypography(
            language = settings.language,
            arabicFontOption = settings.arabicFontOption,
            scale = settings.fontScaleOption.scale
        )
    }
    val monoTypography = remember(settings.fontScaleOption) {
        buildMonoTypography(settings.fontScaleOption.scale)
    }

    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val parentActivityResultOwner = androidx.activity.compose.LocalActivityResultRegistryOwner.current
    val parentBackDispatcherOwner = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current

    val localizedConfig = remember(baseConfig, settings.language) {
        LocaleManager.createLocalizedConfiguration(baseConfig, settings.language)
    }
    val localizedContext = remember(baseContext, settings.language) {
        LocaleManager.createLocalizedContext(baseContext, settings.language)
    }
    val layoutDirection = if (settings.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    if (updateSystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val providedValues = buildList {
        add(LocalThemeSettings provides settings)
        add(LocalMediaForgeMonoTypography provides monoTypography)
        add(LocalConfiguration provides localizedConfig)
        add(LocalContext provides localizedContext)
        add(LocalLayoutDirection provides layoutDirection)
        parentActivityResultOwner?.let {
            add(androidx.activity.compose.LocalActivityResultRegistryOwner provides it)
        }
        parentBackDispatcherOwner?.let {
            add(androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides it)
        }
    }.toTypedArray()

    CompositionLocalProvider(*providedValues) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = typography,
            shapes = MediaForgeShapes,
            content = content
        )
    }
}
