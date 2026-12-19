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

class CapsuleGlanceWidget : GlanceAppWidget() {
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
                        .cornerRadius(28.dp)
                        .background(bg)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(34.dp)
                            .cornerRadius(17.dp)
                            .background(container),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (snapshot.isPlaying) "💿" else "🎵",
                            style = TextStyle(fontSize = 16.sp),
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(8.dp))

                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = snapshot.title,
                            style = TextStyle(
                                color = primaryText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = snapshot.artist,
                            style = TextStyle(
                                color = secondaryText,
                                fontWeight = FontWeight.Normal,
                                fontSize = 11.sp,
                            ),
                            maxLines = 1,
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(4.dp))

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
                                style = TextStyle(fontSize = 13.sp, color = secondaryText),
                            )
                        }

                        Box(
                            modifier = GlanceModifier
                                .size(32.dp)
                                .cornerRadius(16.dp)
                                .background(container)
                                .clickable(actionRunCallback<TogglePlayPauseAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (snapshot.isPlaying) "⏸" else "▶",
                                style = TextStyle(fontSize = 15.sp, color = accent),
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
                                style = TextStyle(fontSize = 13.sp, color = secondaryText),
                            )
                        }
                    }
                }
            }
        }
    }
}

class CapsuleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CapsuleGlanceWidget()
}
