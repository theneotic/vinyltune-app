package com.theneotic.vinylogue.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun VinylogueTheme(
    appearance: VinylogueAppearance = VinylogueAppearance(),
    content: @Composable () -> Unit
) {
    val primaryColor = appearance.customColorHex?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: appearance.accentPalette.primaryColor

    val darkColors = darkColorScheme(
        primary = primaryColor,
        onPrimary = PureBlack,
        primaryContainer = primaryColor.copy(alpha = 0.25f),
        onPrimaryContainer = primaryColor,
        secondary = primaryColor.copy(alpha = 0.8f),
        onSecondary = PureBlack,
        background = if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack else DarkSurface,
        onBackground = TextPrimary,
        surface = if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack else DarkSurfaceElevated,
        onSurface = TextPrimary,
        surfaceVariant = DarkSurfaceCard,
        onSurfaceVariant = TextSecondary,
        outline = BorderSubtle
    )

    val lightColors = lightColorScheme(
        primary = primaryColor,
        onPrimary = Color.White,
        background = Color(0xFFF8F9FA),
        onBackground = Color(0xFF1A1A1A),
        surface = Color.White,
        onSurface = Color(0xFF1A1A1A),
        surfaceVariant = Color(0xFFEFF1F4),
        onSurfaceVariant = Color(0xFF5F6368),
        outline = Color(0xFFE0E0E0)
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
