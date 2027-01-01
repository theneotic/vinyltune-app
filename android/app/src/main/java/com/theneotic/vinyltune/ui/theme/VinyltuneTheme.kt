package com.theneotic.vinyltune.ui.theme

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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

fun generateMonetSurface(baseTone: Color, seedColor: Color, tintFactor: Float = 0.20f): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seedColor.toArgb(), hsv)
    hsv[1] = (hsv[1] * 0.60f).coerceIn(0.28f, 0.72f)
    hsv[2] = hsv[2].coerceIn(0.38f, 0.78f)
    val mutedSeed = Color(android.graphics.Color.HSVToColor(hsv))
    return blendColors(baseTone, mutedSeed, tintFactor)
}

private fun deriveTertiary(primary: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(primary.toArgb(), hsv)
    hsv[0] = (hsv[0] + 38f) % 360f
    hsv[1] = (hsv[1] * 0.85f).coerceIn(0.28f, 0.78f)
    hsv[2] = hsv[2].coerceIn(0.68f, 0.88f)
    return Color(android.graphics.Color.HSVToColor(hsv))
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
    val targetPrimary = if (appearance.dynamicAlbumColorsEnabled && dynamicColor != null) {
        ColorExtractor.ensureComfortableThemeColor(dynamicColor)
    } else {
        appearance.customColorHex?.let {
            runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
        } ?: appearance.accentPalette.primaryColor
    }

    val effectivePrimary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "dynamic_primary"
    )
    val effectiveTertiary = deriveTertiary(effectivePrimary)
    val hasDynamicTrackColor = appearance.dynamicAlbumColorsEnabled && dynamicColor != null
    val isOled = appearance.themeMode == ThemeMode.OLED_BLACK && !hasDynamicTrackColor
    val onPrimaryColor = if (isLight(effectivePrimary)) PureBlack else Color.White

    val darkColors = darkColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = blendColors(Color(0xFF171A21), effectivePrimary, 0.42f),
        onPrimaryContainer = blendColors(Color.White, effectivePrimary, 0.55f),
        secondary = blendColors(effectivePrimary, Color.White, 0.18f),
        onSecondary = onPrimaryColor,
        secondaryContainer = blendColors(Color(0xFF15181F), effectivePrimary, 0.30f),
        onSecondaryContainer = blendColors(Color.White, effectivePrimary, 0.72f),
        tertiary = effectiveTertiary,
        onTertiary = if (isLight(effectiveTertiary)) PureBlack else Color.White,
        tertiaryContainer = blendColors(Color(0xFF171A21), effectiveTertiary, 0.34f),
        onTertiaryContainer = blendColors(Color.White, effectiveTertiary, 0.72f),
        background = if (isOled) PureBlack else generateMonetSurface(Color(0xFF0A0C10), effectivePrimary, if (hasDynamicTrackColor) 0.22f else 0.14f),
        onBackground = TextPrimary,
        surface = if (isOled) Color(0xFF0A0C10) else generateMonetSurface(Color(0xFF101319), effectivePrimary, if (hasDynamicTrackColor) 0.26f else 0.18f),
        onSurface = TextPrimary,
        surfaceVariant = if (isOled) Color(0xFF141720) else generateMonetSurface(Color(0xFF181C24), effectivePrimary, if (hasDynamicTrackColor) 0.32f else 0.24f),
        onSurfaceVariant = blendColors(TextSecondary, effectivePrimary, 0.18f),
        surfaceContainerLowest = if (isOled) PureBlack else generateMonetSurface(Color(0xFF08090D), effectivePrimary, if (hasDynamicTrackColor) 0.18f else 0.10f),
        surfaceContainerLow = if (isOled) Color(0xFF0D1016) else generateMonetSurface(Color(0xFF13171F), effectivePrimary, if (hasDynamicTrackColor) 0.28f else 0.20f),
        surfaceContainer = if (isOled) Color(0xFF141820) else generateMonetSurface(Color(0xFF191E28), effectivePrimary, if (hasDynamicTrackColor) 0.32f else 0.24f),
        surfaceContainerHigh = if (isOled) Color(0xFF1A1F29) else generateMonetSurface(Color(0xFF202633), effectivePrimary, if (hasDynamicTrackColor) 0.36f else 0.28f),
        surfaceContainerHighest = if (isOled) Color(0xFF222836) else generateMonetSurface(Color(0xFF272F3F), effectivePrimary, if (hasDynamicTrackColor) 0.40f else 0.32f),
        outline = generateMonetSurface(Color(0xFF333B4A), effectivePrimary, 0.34f),
        outlineVariant = generateMonetSurface(Color(0xFF262C38), effectivePrimary, 0.28f)
    )

    val lightColors = lightColorScheme(
        primary = effectivePrimary,
        onPrimary = onPrimaryColor,
        primaryContainer = blendColors(Color(0xFFF3F5F8), effectivePrimary, 0.28f),
        onPrimaryContainer = blendColors(Color.Black, effectivePrimary, 0.72f),
        secondary = blendColors(effectivePrimary, Color.Black, 0.10f),
        onSecondary = onPrimaryColor,
        secondaryContainer = blendColors(Color(0xFFECEFF4), effectivePrimary, 0.22f),
        onSecondaryContainer = blendColors(Color.Black, effectivePrimary, 0.72f),
        tertiary = effectiveTertiary,
        onTertiary = if (isLight(effectiveTertiary)) PureBlack else Color.White,
        tertiaryContainer = blendColors(Color(0xFFF2F4F7), effectiveTertiary, 0.24f),
        onTertiaryContainer = blendColors(Color.Black, effectiveTertiary, 0.72f),
        background = generateMonetSurface(Color(0xFFF8F9FB), effectivePrimary, 0.10f),
        onBackground = Color(0xFF141416),
        surface = generateMonetSurface(Color.White, effectivePrimary, 0.08f),
        onSurface = Color(0xFF141416),
        surfaceVariant = generateMonetSurface(Color(0xFFECEFF3), effectivePrimary, 0.16f),
        onSurfaceVariant = Color(0xFF5A5E66),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = generateMonetSurface(Color(0xFFF4F6F9), effectivePrimary, 0.10f),
        surfaceContainer = generateMonetSurface(Color(0xFFECEFF4), effectivePrimary, 0.14f),
        surfaceContainerHigh = generateMonetSurface(Color(0xFFE5E9F0), effectivePrimary, 0.18f),
        surfaceContainerHighest = generateMonetSurface(Color(0xFFDEE3EC), effectivePrimary, 0.22f),
        outline = generateMonetSurface(Color(0xFFD0D6E0), effectivePrimary, 0.22f),
        outlineVariant = generateMonetSurface(Color(0xFFE2E6EE), effectivePrimary, 0.16f)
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
            if (hasDynamicTrackColor) {
                if (isSystemDark) darkColors else lightColors
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
                it.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                it.navigationBarColor = android.graphics.Color.TRANSPARENT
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
