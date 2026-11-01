package com.theneotic.vinyltune.ui.theme

import android.app.Activity
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

fun blendColors(base: Color, overlay: Color, factor: Float): Color {
    val r = base.red + (overlay.red - base.red) * factor
    val g = base.green + (overlay.green - base.green) * factor
    val b = base.blue + (overlay.blue - base.blue) * factor
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), base.alpha)
}

fun isLight(color: Color): Boolean {
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return luminance > 0.5f
}

/**
 * Creates subtle ArchiveTune/Monet neutral tonal surfaces by applying a low-chroma tint (4%-8%)
 * to deep neutral slate backgrounds, preventing harsh raw RGB flooding.
 */
fun generateMonetSurface(baseTone: Color, seedColor: Color, tintFactor: Float = 0.06f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seedColor.toArgb(), hsv)
    hsv[1] = (hsv[1] * 0.15f).coerceIn(0.02f, 0.09f)
    val mutedSeed = Color(android.graphics.Color.HSVToColor(hsv))
    return blendColors(baseTone, mutedSeed, tintFactor)
}

@Composable
fun VinyltuneTheme(
    appearance: VinyltuneAppearance = VinyltuneAppearance(),
    dynamicColor: Color? = null,
    content: @Composable () -> Unit
) {
    val effectivePrimary = if (appearance.dynamicAlbumColorsEnabled && dynamicColor != null) {
        ColorExtractor.ensureComfortableThemeColor(dynamicColor)
    } else {
        appearance.customColorHex?.let {
            runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
        } ?: appearance.accentPalette.primaryColor
    }

    val onPrimaryColor = if (isLight(effectivePrimary)) PureBlack else Color.White

    val darkColors = darkColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = blendColors(Color(0xFF1B212D), effectivePrimary, 0.25f),
        onPrimaryContainer = blendColors(Color.White, effectivePrimary, 0.85f),
        secondary = effectivePrimary.copy(alpha = 0.90f),
        onSecondary = onPrimaryColor,
        secondaryContainer = blendColors(Color(0xFF161B24), effectivePrimary, 0.20f),
        onSecondaryContainer = effectivePrimary,
        background = if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack else generateMonetSurface(Color(0xFF0F1115), effectivePrimary, 0.05f),
        onBackground = TextPrimary,
        surface = if (appearance.themeMode == ThemeMode.OLED_BLACK) Color(0xFF0C0E12) else generateMonetSurface(Color(0xFF14171E), effectivePrimary, 0.08f),
        onSurface = TextPrimary,
        surfaceVariant = if (appearance.themeMode == ThemeMode.OLED_BLACK) Color(0xFF151820) else generateMonetSurface(Color(0xFF1D212A), effectivePrimary, 0.12f),
        onSurfaceVariant = TextSecondary,
        surfaceContainer = if (appearance.themeMode == ThemeMode.OLED_BLACK) Color(0xFF181C26) else generateMonetSurface(Color(0xFF222733), effectivePrimary, 0.15f),
        surfaceContainerHigh = if (appearance.themeMode == ThemeMode.OLED_BLACK) Color(0xFF1F2430) else generateMonetSurface(Color(0xFF272D3A), effectivePrimary, 0.18f),
        outline = generateMonetSurface(Color(0xFF333B4A), effectivePrimary, 0.20f)
    )

    val lightColors = lightColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = blendColors(Color(0xFFEEF2F9), effectivePrimary, 0.22f),
        onPrimaryContainer = effectivePrimary,
        secondary = effectivePrimary.copy(alpha = 0.88f),
        onSecondary = onPrimaryColor,
        secondaryContainer = blendColors(Color(0xFFE5EAF3), effectivePrimary, 0.18f),
        onSecondaryContainer = effectivePrimary,
        background = generateMonetSurface(Color(0xFFF7F8FA), effectivePrimary, 0.06f),
        onBackground = Color(0xFF141416),
        surface = generateMonetSurface(Color.White, effectivePrimary, 0.04f),
        onSurface = Color(0xFF141416),
        surfaceVariant = generateMonetSurface(Color(0xFFEFF1F4), effectivePrimary, 0.10f),
        onSurfaceVariant = Color(0xFF5F6368),
        outline = generateMonetSurface(Color(0xFFDFE2E6), effectivePrimary, 0.15f)
    )

    val colorScheme = when (appearance.themeMode) {
        ThemeMode.LIGHT -> lightColors
        else -> darkColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let {
                it.statusBarColor = colorScheme.background.toArgb()
                it.navigationBarColor = colorScheme.background.toArgb()
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = appearance.themeMode == ThemeMode.LIGHT
                    isAppearanceLightNavigationBars = appearance.themeMode == ThemeMode.LIGHT
                }
            }
        }
    }

    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
