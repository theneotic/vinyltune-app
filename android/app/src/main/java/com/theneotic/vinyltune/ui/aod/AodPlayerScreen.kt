package com.theneotic.vinyltune.ui.aod

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.ui.theme.AodClockStyle
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import com.theneotic.vinyltune.vinyl.model.SurfaceStyle
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager
import com.theneotic.vinyltune.vinyl.ui.VinylAodContent
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-black AMOLED Always-On Display styled after minimal lock-screen music cards:
 * - Date + crisp large centered clock + subtle battery readout
 * - Clean rounded album cover (with subtle vinyl groove fallback)
 * - Track title, artist, optional live lyric ticker, and hairline progress bar
 * - Minimal prev / play-pause / next controls operable without unlocking
 * - Pixel shift burn-in protection, proximity blackout, and shake/tap to wake
 */
@Composable
fun AodPlayerScreen(
    title: String,
    artist: String,
    isPlaying: Boolean,
    onDismissAod: () -> Unit,
    currentLyricLine: String? = null,
    coverUrl: String? = null,
    progressFraction: Float = 0f,
    onPlayPause: (() -> Unit)? = null,
    onSkipPrevious: (() -> Unit)? = null,
    onSkipNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val experience by VinylModeManager.experience.collectAsState()
    val brightness = appearance.aodBrightness.coerceIn(0.20f, 1.0f)

    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
    var batteryPct by remember { mutableIntStateOf(100) }
    var nearProximity by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            currentTime = timeFormat.format(now)
            currentDate = dateFormat.format(now)
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.let {
                val p = it.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (p in 0..100) batteryPct = p
            }
            delay(1000L)
        }
    }

    DisposableEffect(appearance.aodProximityBlackout, appearance.aodShakeToUnlock) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val prox = if (appearance.aodProximityBlackout) sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) else null
        val accel = if (appearance.aodShakeToUnlock) sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_PROXIMITY -> {
                        val maxRange = prox?.maximumRange ?: 5f
                        nearProximity = event.values.firstOrNull()?.let { it < maxRange } ?: false
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        val g = sqrt(
                            event.values[0] * event.values[0] +
                                event.values[1] * event.values[1] +
                                event.values[2] * event.values[2]
                        ) / SensorManager.GRAVITY_EARTH
                        if (g > 2.3f) onDismissAod()
                    }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        prox?.let { sm?.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
        accel?.let { sm?.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm?.unregisterListener(listener) }
    }

    val pixelShiftX = remember { Animatable(0f) }
    val pixelShiftY = remember { Animatable(0f) }

    LaunchedEffect(appearance.aodPixelShift) {
        if (!appearance.aodPixelShift) {
            pixelShiftX.snapTo(0f)
            pixelShiftY.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            delay(60_000L)
            pixelShiftX.animateTo((-6..6).random().toFloat(), tween(3000))
            pixelShiftY.animateTo((-6..6).random().toFloat(), tween(3000))
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "aodVinylSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aodRotation",
    )

    if (nearProximity) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissAod,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (experience.aodStyle == SurfaceStyle.VINYL) {
            VinylAodContent(
                clockText = currentTime,
                dateText = currentDate,
                batteryPercent = batteryPct,
                title = title.ifBlank { "Vinyltune" },
                artist = artist.ifBlank { "Ready to play" },
                lyricLine = if (appearance.aodShowLyricTicker) currentLyricLine else null,
                progress = progressFraction.coerceIn(0f, 1f),
                timeLabel = "${(progressFraction.coerceIn(0f, 1f) * 100).toInt()}%",
                isPlaying = isPlaying,
                onPrevious = { onSkipPrevious?.invoke() },
                onTogglePlay = { onPlayPause?.invoke() },
                onNext = { onSkipNext?.invoke() },
                modifier = Modifier.offset(x = pixelShiftX.value.dp, y = pixelShiftY.value.dp),
            )
        } else {
            Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(x = pixelShiftX.value.dp, y = pixelShiftY.value.dp)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Minimal Date + Clock
            when (appearance.aodClockStyle) {
                AodClockStyle.DIGITAL -> {
                    Text(
                        text = currentDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.50f * brightness),
                        letterSpacing = 0.8.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = currentTime,
                        fontSize = 58.sp,
                        fontWeight = FontWeight.Thin,
                        color = Color.White.copy(alpha = 0.92f * brightness),
                        letterSpacing = 2.sp,
                    )
                }
                AodClockStyle.MINIMAL -> {
                    Text(
                        text = "$currentDate  ·  $currentTime",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White.copy(alpha = 0.82f * brightness),
                        letterSpacing = 1.5.sp,
                    )
                }
                AodClockStyle.ANALOG_DIAL -> {
                    val cal = remember(currentTime) { Calendar.getInstance() }
                    val hr = (cal.get(Calendar.HOUR) % 12) + cal.get(Calendar.MINUTE) / 60f
                    val min = cal.get(Calendar.MINUTE).toFloat()
                    Canvas(modifier = Modifier.size(84.dp)) {
                        val c = Offset(size.width / 2, size.height / 2)
                        val rad = size.minDimension / 2f
                        drawCircle(Color.White.copy(alpha = 0.25f * brightness), rad, c, style = Stroke(2f))
                        val hrRad = Math.toRadians((hr * 30.0) - 90.0)
                        val minRad = Math.toRadians((min * 6.0) - 90.0)
                        drawLine(
                            Color.White.copy(alpha = 0.85f * brightness),
                            c,
                            Offset(c.x + (rad * 0.5f) * cos(hrRad).toFloat(), c.y + (rad * 0.5f) * sin(hrRad).toFloat()),
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.65f * brightness),
                            c,
                            Offset(c.x + (rad * 0.78f) * cos(minRad).toFloat(), c.y + (rad * 0.78f) * sin(minRad).toFloat()),
                            strokeWidth = 2f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                AodClockStyle.HIDDEN -> Unit
            }

            if (appearance.aodShowBattery) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "$batteryPct%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.42f * brightness),
                    letterSpacing = 1.sp,
                )
            }

            Spacer(Modifier.height(36.dp))

            // 2. Dimmed Rounded Album Artwork (or subtle vinyl silhouette fallback)
            if (!coverUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f * brightness), RoundedCornerShape(18.dp))
                        .background(Color(0xFF111111)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha((0.88f * brightness).coerceIn(0.25f, 0.95f)),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .rotate(if (isPlaying && !appearance.reduceAnimation) rotation else 0f),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2, size.height / 2)
                        val r = size.width / 2
                        drawCircle(Color.White.copy(alpha = 0.06f * brightness), r, center)
                        drawCircle(Color.White.copy(alpha = 0.20f * brightness), r, center, style = Stroke(1.dp.toPx()))
                        for (groove in 24..70 step 8) {
                            drawCircle(Color.White.copy(alpha = 0.04f * brightness), groove.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                        }
                        drawCircle(Color.White.copy(alpha = 0.45f * brightness), 8.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            // 3. Track Title & Artist
            Text(
                text = title.ifBlank { "Vinyltune" },
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f * brightness),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = artist.ifBlank { "Ready to play" },
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.52f * brightness),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            // 4. Optional Live Synced Lyric Ticker
            if (appearance.aodShowLyricTicker && !currentLyricLine.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = currentLyricLine,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.65f * brightness),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            // 5. Hairline Progress Bar
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f * brightness)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.78f * brightness)),
                )
            }

            // 6. Minimal Lock-Screen Controls
            if (onPlayPause != null || onSkipPrevious != null || onSkipNext != null) {
                Spacer(Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    IconButton(
                        onClick = { onSkipPrevious?.invoke() },
                        enabled = onSkipPrevious != null,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White.copy(alpha = 0.72f * brightness),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.32f * brightness), CircleShape)
                            .background(Color.White.copy(alpha = 0.08f * brightness))
                            .clickable(enabled = onPlayPause != null) { onPlayPause?.invoke() },
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White.copy(alpha = 0.90f * brightness),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = { onSkipNext?.invoke() },
                        enabled = onSkipNext != null,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White.copy(alpha = 0.72f * brightness),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = if (appearance.aodShakeToUnlock) "Tap anywhere or shake to wake" else "Tap anywhere to wake",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.30f * brightness),
                letterSpacing = 0.8.sp,
            )
        }
        }
    }
}
