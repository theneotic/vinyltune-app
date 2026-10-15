package com.theneotic.vinylogue.ui.widgets

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.theneotic.vinylogue.service.VinyloguePlaybackService

class TurntableGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isPlaying = VinyloguePlaybackService.instance?.isPlaying() ?: false

        provideContent {
            GlanceTheme {
                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(14.dp)
                        .background(GlanceTheme.colors.surface),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Turntable Vinyl Icon
                    Box(
                        modifier = GlanceModifier
                            .size(68.dp)
                            .background(GlanceTheme.colors.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "💿",
                            style = TextStyle(fontSize = 32.sp)
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(14.dp))

                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "VINYLOGUE",
                            style = TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        )
                        Text(
                            text = if (isPlaying) "Now Spinning" else "Turntable Ready",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            )
                        )
                    }

                    Box(
                        modifier = GlanceModifier
                            .size(48.dp)
                            .clickable {
                                val s = VinyloguePlaybackService.instance
                                if (s != null) {
                                    if (s.isPlaying()) s.pause() else s.resume()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPlaying) "⏸" else "▶",
                            style = TextStyle(fontSize = 22.sp, color = GlanceTheme.colors.primary)
                        )
                    }
                }
            }
        }
    }
}

class TurntableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TurntableGlanceWidget()
}
