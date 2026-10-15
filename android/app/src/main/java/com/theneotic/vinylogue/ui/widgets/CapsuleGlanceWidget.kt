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

class CapsuleGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isPlaying = VinyloguePlaybackService.instance?.isPlaying() ?: false

        provideContent {
            GlanceTheme {
                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .background(GlanceTheme.colors.surface),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(38.dp)
                            .background(GlanceTheme.colors.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🎵", style = TextStyle(fontSize = 18.sp))
                    }

                    Spacer(modifier = GlanceModifier.width(10.dp))

                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = if (isPlaying) "Playing Vinyl" else "Vinylogue",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        )
                    }

                    Box(
                        modifier = GlanceModifier
                            .size(36.dp)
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
                            style = TextStyle(fontSize = 18.sp, color = GlanceTheme.colors.primary)
                        )
                    }
                }
            }
        }
    }
}

class CapsuleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CapsuleGlanceWidget()
}
