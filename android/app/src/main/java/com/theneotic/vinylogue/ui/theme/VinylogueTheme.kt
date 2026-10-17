package com.theneotic.vinylogue.ui.theme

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

@Composable
fun VinylogueTheme(
    appearance: VinylogueAppearance = VinylogueAppearance(),
    dynamicColor: Color? = null,
    content: @Composable () -> Unit
) {
    val effectivePrimary = if (appearance.dynamicAlbumColorsEnabled && dynamicColor != null) {
        dynamicColor
    } else {
        appearance.customColorHex?.let {
            runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
        } ?: appearance.accentPalette.primaryColor
    }

    val onPrimaryColor = if (isLight(effectivePrimary)) PureBlack else Color.White

    val darkColors = darkColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = effectivePrimary.copy(alpha = 0.25f),
        onPrimaryContainer = effectivePrimary,
        secondary = effectivePrimary.copy(alpha = 0.85f),
        onSecondary = onPrimaryColor,
        background = if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack else blendColors(DarkSurface, effectivePrimary, 0.05f),
        onBackground = TextPrimary,
        surface = if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack else blendColors(DarkSurfaceElevated, effectivePrimary, 0.07f),
        onSurface = TextPrimary,
        surfaceVariant = blendColors(DarkSurfaceCard, effectivePrimary, 0.12f),
        onSurfaceVariant = TextSecondary,
        outline = blendColors(BorderSubtle, effectivePrimary, 0.18f)
    )

    val lightColors = lightColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = effectivePrimary.copy(alpha = 0.18f),
        onPrimaryContainer = effectivePrimary,
        secondary = effectivePrimary.copy(alpha = 0.85f),
        onSecondary = onPrimaryColor,
        background = blendColors(Color(0xFFF7F8FA), effectivePrimary, 0.04f),
        onBackground = Color(0xFF141416),
        surface = Color.White,
        onSurface = Color(0xFF141416),
        surfaceVariant = blendColors(Color(0xFFEFF1F4), effectivePrimary, 0.08f),
        onSurfaceVariant = Color(0xFF5F6368),
        outline = blendColors(Color(0xFFDFE2E6), effectivePrimary, 0.15f)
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
