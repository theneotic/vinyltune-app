package com.theneotic.vinyltune.vinyl.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors

/**
 * Vinyl-Mode Mini-Player bar with a spinning auto-colored vinyl disc peeking from the left edge,
 * aligned strictly to the same `12.dp` horizontal gutter as the Liquid Glass MiniPlayer.
 */
@Composable
fun VinylMiniPlayer(
    title: String,
    artist: String,
    isPlaying: Boolean,
    progress: Float,
    palette: VinylPaletteColors = VinylPaletteColors(),
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "vinylMiniSpin")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vinylMiniAngle",
    )
    val effectiveAngle = if (isPlaying) spinDeg else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xEE2B1E14),
                        Color(0xEE1A1512),
                        Color(0xEE14110F),
                    )
                )
            )
            .border(1.dp, Color(0x44D4A35A), RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPlayer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(46.dp)) {
                    rotate(degrees = effectiveAngle) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(palette.dominant, Color(0xFF121010)),
                                center = center,
                                radius = size.minDimension / 2f,
                            )
                        )
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.35f),
                            radius = size.minDimension * 0.38f,
                            style = Stroke(width = 1.2f),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = size.minDimension * 0.44f,
                            style = Stroke(width = 0.9f),
                        )
                        drawCircle(color = palette.labelBg, radius = size.minDimension * 0.19f)
                        drawCircle(color = palette.secondary, radius = size.minDimension * 0.06f)
                        // Marker dot so spinning is visible even on solid wax
                        drawCircle(
                            color = palette.glow.copy(alpha = 0.85f),
                            radius = 2.6f,
                            center = Offset(center.x + size.minDimension * 0.32f, center.y),
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title.ifBlank { "Ready to Spin" },
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist.ifBlank { "Vinyl Deck" },
                    color = Color(0xFFD2B48C),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color(0xFFF0D4A8),
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color(0xFFD8D0C6),
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = palette.glow,
            trackColor = Color(0x22FFFFFF),
        )
    }
}
