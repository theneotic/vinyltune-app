package com.theneotic.vinyltune.ui.aod

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.ui.theme.AodClockStyle
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun AodPlayerScreen(
    title: String,
    artist: String,
    isPlaying: Boolean,
    onDismissAod: () -> Unit,
    currentLyricLine: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appearance = LocalAppearance.current
    val brightness = appearance.aodBrightness.coerceIn(0.15f, 1.0f)

    var currentTime by remember { mutableStateOf("") }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var batteryPct by remember { mutableIntStateOf(100) }
    var nearProximity by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = timeFormat.format(Date())
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.let {
                val p = it.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (p in 0..100) batteryPct = p
            }
            delay(1000)
        }
    }

    // Optional proximity blackout & shake-to-unlock sensor listener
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
            delay(60000)
            pixelShiftX.animateTo((-6..6).random().toFloat(), tween(3000))
            pixelShiftY.animateTo((-6..6).random().toFloat(), tween(3000))
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "aodVinylSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aodRotation"
    )

    if (nearProximity) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onDismissAod),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.offset(x = pixelShiftX.value.dp, y = pixelShiftY.value.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when (appearance.aodClockStyle) {
                AodClockStyle.DIGITAL -> {
                    Text(
                        text = currentTime,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White.copy(alpha = 0.9f * brightness),
                        letterSpacing = 2.sp
                    )
                }
                AodClockStyle.MINIMAL -> {
                    Text(
                        text = currentTime,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Thin,
                        color = Color.White.copy(alpha = 0.8f * brightness),
                        letterSpacing = 4.sp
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
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.65f * brightness),
                            c,
                            Offset(c.x + (rad * 0.78f) * cos(minRad).toFloat(), c.y + (rad * 0.78f) * sin(minRad).toFloat()),
                            strokeWidth = 2f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                AodClockStyle.HIDDEN -> Unit
            }

            if (appearance.aodShowBattery) {
                Text(
                    text = "$batteryPct%",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.45f * brightness),
                    letterSpacing = 1.sp
                )
            }

            // Minimalist Spinning Vinyl Silhouette
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .rotate(if (isPlaying && !appearance.reduceAnimation) rotation else 0f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val r = size.width / 2
                    drawCircle(Color.White.copy(alpha = 0.08f * brightness), r, center)
                    drawCircle(Color.White.copy(alpha = 0.25f * brightness), r, center, style = Stroke(1.dp.toPx()))
                    for (groove in 24..70 step 8) {
                        drawCircle(Color.White.copy(alpha = 0.04f * brightness), groove.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                    }
                    drawCircle(Color.White.copy(alpha = 0.5f * brightness), 8.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.ifBlank { "Vinyltune" },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f * brightness)
                )
                Text(
                    text = artist.ifBlank { "Ambient Turntable" },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.5f * brightness)
                )
            }

            if (appearance.aodShowLyricTicker && !currentLyricLine.isNullOrBlank()) {
                Text(
                    text = currentLyricLine,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.65f * brightness),
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }

            Text(
                text = if (appearance.aodShakeToUnlock) "Tap or shake to awaken" else "Tap to awaken",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.3f * brightness),
                letterSpacing = 1.sp
            )
        }
    }
}
