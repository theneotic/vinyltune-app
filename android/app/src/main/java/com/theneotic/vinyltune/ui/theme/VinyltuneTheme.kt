package com.theneotic.vinyltune.ui.theme

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.theneotic.vinyltune.R
import java.io.File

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

fun generateMonetSurface(baseTone: Color, seedColor: Color, tintFactor: Float = 0.06f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seedColor.toArgb(), hsv)
    hsv[1] = (hsv[1] * 0.15f).coerceIn(0.02f, 0.09f)
    val mutedSeed = Color(android.graphics.Color.HSVToColor(hsv))
    return blendColors(baseTone, mutedSeed, tintFactor)
}

private fun loadCustomFontFamily(context: Context, uriStr: String?): FontFamily? {
    if (uriStr.isNullOrBlank()) return null
    return runCatching {
        val uri = Uri.parse(uriStr)
        val cacheFile = File(context.cacheDir, "custom_ui_font.ttf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            cacheFile.outputStream().use { output -> input.copyTo(output) }
        }
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            FontFamily(Typeface.createFromFile(cacheFile))
        } else null
    }.getOrNull()
}

private fun scaleTypography(base: Typography, family: FontFamily, scale: Float): Typography {
    fun s(v: androidx.compose.ui.text.TextStyle) = v.copy(
        fontFamily = family,
        fontSize = (v.fontSize.value * scale).sp,
        lineHeight = (v.lineHeight.value * scale).sp
    )
    return base.copy(
        displayLarge = s(base.displayLarge),
        displayMedium = s(base.displayMedium),
        displaySmall = s(base.displaySmall),
        headlineLarge = s(base.headlineLarge),
        headlineMedium = s(base.headlineMedium),
        headlineSmall = s(base.headlineSmall),
        titleLarge = s(base.titleLarge),
        titleMedium = s(base.titleMedium),
        titleSmall = s(base.titleSmall),
        bodyLarge = s(base.bodyLarge),
        bodyMedium = s(base.bodyMedium),
        bodySmall = s(base.bodySmall),
        labelLarge = s(base.labelLarge),
        labelMedium = s(base.labelMedium),
        labelSmall = s(base.labelSmall),
    )
}

@Composable
fun VinyltuneTheme(
    appearance: VinyltuneAppearance = VinyltuneAppearance(),
    dynamicColor: Color? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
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
        surfaceContainer = generateMonetSurface(Color(0xFFECEEF2), effectivePrimary, 0.08f),
        surfaceContainerHigh = generateMonetSurface(Color(0xFFE5E8EE), effectivePrimary, 0.10f),
        outline = generateMonetSurface(Color(0xFFDFE2E6), effectivePrimary, 0.15f)
    )

    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val isScheduledDark = remember(appearance.themeMode, appearance.scheduledDarkMode, appearance.darkStartHour, appearance.darkEndHour) {
        if (!appearance.scheduledDarkMode && appearance.themeMode != ThemeMode.SCHEDULED) {
            false
        } else {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val start = appearance.darkStartHour
            val end = appearance.darkEndHour
            if (start <= end) hour in start until end else (hour >= start || hour < end)
        }
    }
    val colorScheme = when (appearance.themeMode) {
        ThemeMode.LIGHT -> if (appearance.scheduledDarkMode && isScheduledDark) darkColors else lightColors
        ThemeMode.SCHEDULED -> if (isScheduledDark) darkColors else lightColors
        ThemeMode.SYSTEM_DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (isSystemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (isSystemDark) darkColors else lightColors
            }
        }
        else -> darkColors
    }

    val fontFamily = remember(appearance.appFontStyle, appearance.customFontUri) {
        when (appearance.appFontStyle) {
            AppFontStyle.VAZIRMATN -> FontFamily(Font(R.font.vazirmatn_regular))
            AppFontStyle.SERIF_EDITORIAL -> FontFamily.Serif
            AppFontStyle.MONOSPACE_TECH -> FontFamily.Monospace
            AppFontStyle.CUSTOM_TTF -> loadCustomFontFamily(context, appearance.customFontUri) ?: FontFamily.SansSerif
            else -> FontFamily.SansSerif
        }
    }
    val customTypography = remember(fontFamily, appearance.uiScale) {
        scaleTypography(Typography, fontFamily, appearance.uiScale)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let {
                @Suppress("DEPRECATION")
                it.statusBarColor = colorScheme.background.toArgb()
                @Suppress("DEPRECATION")
                it.navigationBarColor = colorScheme.background.toArgb()
                val isLightMode = (appearance.themeMode == ThemeMode.LIGHT && !(appearance.scheduledDarkMode && isScheduledDark)) ||
                    (appearance.themeMode == ThemeMode.SCHEDULED && !isScheduledDark) ||
                    (appearance.themeMode == ThemeMode.SYSTEM_DYNAMIC && !isSystemDark)
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = isLightMode
                    isAppearanceLightNavigationBars = isLightMode
                }
                if (appearance.blockScreenshots) {
                    it.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    it.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && appearance.highRefreshRate120Hz) {
                    runCatching {
                        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            view.display
                        } else {
                            @Suppress("DEPRECATION")
                            (view.context as Activity).windowManager.defaultDisplay
                        }
                        val bestMode = display?.supportedModes?.maxByOrNull { m -> m.refreshRate }
                        if (bestMode != null && it.attributes.preferredDisplayModeId != bestMode.modeId) {
                            val attrs = it.attributes
                            attrs.preferredDisplayModeId = bestMode.modeId
                            it.attributes = attrs
                        }
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = customTypography,
            content = content
        )
    }
}
