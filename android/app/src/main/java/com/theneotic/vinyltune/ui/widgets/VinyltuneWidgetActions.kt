package com.theneotic.vinyltune.ui.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import kotlinx.coroutines.delay

class TogglePlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendPlaybackAction(context, VinyltunePlaybackService.ACTION_PLAY_PAUSE)
        delay(150L)
        refreshAllWidgets(context)
    }
}

class SkipNextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendPlaybackAction(context, VinyltunePlaybackService.ACTION_NEXT)
        delay(150L)
        refreshAllWidgets(context)
    }
}

class SkipPrevAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendPlaybackAction(context, VinyltunePlaybackService.ACTION_PREVIOUS)
        delay(150L)
        refreshAllWidgets(context)
    }
}

internal fun sendPlaybackAction(context: Context, action: String) {
    val intent = Intent(context, VinyltunePlaybackService::class.java).apply {
        this.action = action
    }
    try {
        ContextCompat.startForegroundService(context, intent)
    } catch (_: Exception) {
        runCatching { context.startService(intent) }
    }
}

internal suspend fun refreshAllWidgets(context: Context) {
    runCatching { TurntableGlanceWidget().updateAll(context) }
    runCatching { CapsuleGlanceWidget().updateAll(context) }
}

internal data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
)

internal fun readWidgetSnapshot(): WidgetSnapshot {
    val service = VinyltunePlaybackService.instance
    val meta = runCatching { service?.exoPlayer?.currentMediaItem?.mediaMetadata }.getOrNull()
    val title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: "VinylTune"
    val artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Tap to play"
    val isPlaying = runCatching { service?.isPlaying() }.getOrNull() ?: false
    return WidgetSnapshot(title = title, artist = artist, isPlaying = isPlaying)
}

internal data class WidgetSurfaceStyle(
    val useExplicitColors: Boolean,
    val background: Color,
    val container: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
)

internal fun readWidgetSurfaceStyle(context: Context): WidgetSurfaceStyle {
    val prefs = context.getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE)
    val syncTheme = prefs.getBoolean("sync_glance_widget_theme", true)
    val themeMode = prefs.getString("widget_theme_mode", "OLED_BLACK") ?: "OLED_BLACK"
    val accentName = prefs.getString("widget_accent", "VINYL_GOLD") ?: "VINYL_GOLD"

    val accentColor = when (accentName) {
        "NEON_CYAN" -> Color(0xFF00E5FF)
        "SUNSET_ORANGE" -> Color(0xFFFF6E40)
        "CRIMSON_VELVET" -> Color(0xFFFF1744)
        "EMERALD_FOREST" -> Color(0xFF00E676)
        "PURPLE_VELVET" -> Color(0xFFD500F9)
        "APPLE_RED" -> Color(0xFFFA2D48)
        else -> if (themeMode == "LIGHT") Color(0xFF9C7622) else Color(0xFFE8C88B)
    }

    if (!syncTheme) {
        return WidgetSurfaceStyle(
            useExplicitColors = false,
            background = Color(0xFF141418),
            container = Color(0xFF22222A),
            primaryText = Color(0xFFF5F5F7),
            secondaryText = Color(0xFFA1A1AA),
            accent = accentColor,
        )
    }

    return when (themeMode) {
        "OLED_BLACK" -> WidgetSurfaceStyle(
            useExplicitColors = true,
            background = Color(0xFF000000),
            container = Color(0xFF141418),
            primaryText = Color(0xFFF5F5F7),
            secondaryText = Color(0xFFA1A1AA),
            accent = accentColor,
        )
        "DARK" -> WidgetSurfaceStyle(
            useExplicitColors = true,
            background = Color(0xFF141418),
            container = Color(0xFF1E1E25),
            primaryText = Color(0xFFF5F5F7),
            secondaryText = Color(0xFFA1A1AA),
            accent = accentColor,
        )
        "LIGHT" -> WidgetSurfaceStyle(
            useExplicitColors = true,
            background = Color(0xFFFAF8F5),
            container = Color(0xFFEDE8DF),
            primaryText = Color(0xFF18181B),
            secondaryText = Color(0xFF5A5A64),
            accent = accentColor,
        )
        else -> WidgetSurfaceStyle(
            useExplicitColors = false,
            background = Color(0xFF141418),
            container = Color(0xFF22222A),
            primaryText = Color(0xFFF5F5F7),
            secondaryText = Color(0xFFA1A1AA),
            accent = accentColor,
        )
    }
}
