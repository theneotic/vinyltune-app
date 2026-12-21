package com.theneotic.vinyltune.vinyl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-black AMOLED **Vinyl Lock-Screen AOD** matching the uploaded neon-outline mockup.
 * Ultra-low pixel fill ratio keeps OLED burn-in risk minimal and power draw tiny.
 */
@Composable
fun VinylAodContent(
    clockText: String,
    dateText: String,
    batteryPercent: Int,
    title: String,
    artist: String,
    lyricLine: String?,
    progress: Float,
    timeLabel: String,
    isPlaying: Boolean,
    accentColor: Color = Color(0xFFFF6B3D),
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "ALWAYS-ON DISPLAY (AOD)",
                color = Color(0xFF7D7872),
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = clockText,
                color = Color(0xFFE8E2D8),
                fontSize = 58.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = 2.sp,
            )
            Text(
                text = dateText.uppercase(),
                color = Color(0xFFA29B92),
                fontSize = 12.sp,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = Color(0xFF9C958C),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "$batteryPercent%",
                    color = Color(0xFF9C958C),
                    fontSize = 11.sp,
                )
            }
        }

        // Glowing minimal wireframe vinyl outline + ember tonearm
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(1f),
        ) {
            val c = Offset(size.width * 0.48f, size.height * 0.52f)
            val r = size.minDimension * 0.42f

            // Soft outer neon halo (still very low luminance for AMOLED safety)
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = r,
                center = c,
                style = Stroke(width = 14f),
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.9f),
                radius = r,
                center = c,
                style = Stroke(width = 3f),
            )

            // Fine outline grooves
            for (frac in listOf(0.86f, 0.72f, 0.58f, 0.46f)) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.24f),
                    radius = r * frac,
                    center = c,
                    style = Stroke(width = 1.2f),
                )
            }
            // Center label & spindle
            drawCircle(
                color = accentColor.copy(alpha = 0.8f),
                radius = r * 0.30f,
                center = c,
                style = Stroke(width = 2.4f),
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.9f),
                radius = r * 0.06f,
                center = c,
                style = Stroke(width = 2f),
            )

            // Wireframe S-curve tonearm + glowing stylus tip
            val pivot = Offset(c.x + r * 0.82f, c.y - r * 0.76f)
            val armAngle = Math.toRadians((115f + progress.coerceIn(0f, 1f) * 20f).toDouble())
            val needle = Offset(
                x = pivot.x + (cos(armAngle) * r * 1.15f).toFloat(),
                y = pivot.y + (sin(armAngle) * r * 1.15f).toFloat(),
            )
            drawCircle(color = accentColor.copy(alpha = 0.8f), radius = 14f, center = pivot, style = Stroke(width = 2.4f))
            val path = Path().apply {
                moveTo(pivot.x, pivot.y)
                quadraticTo(pivot.x + 12f, (pivot.y + needle.y) * 0.5f, needle.x, needle.y)
            }
            drawPath(path, color = accentColor.copy(alpha = 0.85f), style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            // Ember stylus contact glow
            drawCircle(color = accentColor.copy(alpha = if (isPlaying) 0.45f else 0.15f), radius = 12f, center = needle)
            drawCircle(color = Color(0xFFFFD8A8), radius = 3.5f, center = needle)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title.uppercase(),
                color = Color(0xFFE8E2D8),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist,
                color = accentColor.copy(alpha = 0.9f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))

            // Curved amber progress arc
            Box(modifier = Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxWidth(0.86f).height(24.dp)) {
                    val arcTop = 6f
                    drawArc(
                        color = Color(0x33FFFFFF),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(0f, arcTop),
                        size = Size(size.width, size.height * 2.2f),
                        style = Stroke(width = 3f, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = Color(0xFFE6B56E),
                        startAngle = 200f,
                        sweepAngle = 140f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(0f, arcTop),
                        size = Size(size.width, size.height * 2.2f),
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = timeLabel,
                    color = Color(0xFFA29B92),
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color(0xFFD6B98E), modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFFF0D4A8),
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color(0xFFD6B98E), modifier = Modifier.size(26.dp))
                }
            }

            if (!lyricLine.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = lyricLine,
                    color = Color(0xFF9C958C),
                    fontSize = 11.sp,
                    fontStyle = FontStyle.Italic,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "AOD Mode • Active",
                color = Color(0xFF6B655F),
                fontSize = 10.sp,
            )
        }
    }
}
