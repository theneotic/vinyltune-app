package com.theneotic.vinyltune.ui.widgets

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

class TurntableGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = readWidgetSnapshot()
        val style = readWidgetSurfaceStyle(context)

        provideContent {
            GlanceTheme {
                val bg = if (style.useExplicitColors) ColorProvider(style.background) else GlanceTheme.colors.surface
                val container = if (style.useExplicitColors) ColorProvider(style.container) else GlanceTheme.colors.primaryContainer
                val primaryText = if (style.useExplicitColors) ColorProvider(style.primaryText) else GlanceTheme.colors.onSurface
                val secondaryText = if (style.useExplicitColors) ColorProvider(style.secondaryText) else GlanceTheme.colors.onSurfaceVariant
                val accent = if (style.useExplicitColors) ColorProvider(style.accent) else GlanceTheme.colors.primary

                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(20.dp)
                        .background(bg)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Turntable Vinyl Disc Badge
                    Box(
                        modifier = GlanceModifier
                            .size(48.dp)
                            .cornerRadius(24.dp)
                            .background(container),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "💿",
                            style = TextStyle(fontSize = 24.sp),
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(10.dp))

                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = if (snapshot.isPlaying) "NOW SPINNING" else "VINYLTUNE",
                            style = TextStyle(
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = snapshot.title,
                            style = TextStyle(
                                color = primaryText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = snapshot.artist,
                            style = TextStyle(
                                color = secondaryText,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                            ),
                            maxLines = 1,
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(6.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = GlanceModifier
                                .size(28.dp)
                                .cornerRadius(14.dp)
                                .clickable(actionRunCallback<SkipPrevAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⏮",
                                style = TextStyle(fontSize = 14.sp, color = secondaryText),
                            )
                        }

                        Box(
                            modifier = GlanceModifier
                                .size(36.dp)
                                .cornerRadius(18.dp)
                                .background(container)
                                .clickable(actionRunCallback<TogglePlayPauseAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (snapshot.isPlaying) "⏸" else "▶",
                                style = TextStyle(fontSize = 18.sp, color = accent),
                            )
                        }

                        Box(
                            modifier = GlanceModifier
                                .size(28.dp)
                                .cornerRadius(14.dp)
                                .clickable(actionRunCallback<SkipNextAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⏭",
                                style = TextStyle(fontSize = 14.sp, color = secondaryText),
                            )
                        }
                    }
                }
            }
        }
    }
}

class TurntableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TurntableGlanceWidget()
}
