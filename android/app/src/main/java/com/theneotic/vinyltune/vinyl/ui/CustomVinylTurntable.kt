package com.theneotic.vinyltune.vinyl.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.theneotic.vinyltune.vinyl.fx.StylusEffectsEngine
import com.theneotic.vinyltune.vinyl.model.CounterweightStyle
import com.theneotic.vinyltune.vinyl.model.PlatterStyle
import com.theneotic.vinyltune.vinyl.model.PlinthStyle
import com.theneotic.vinyltune.vinyl.model.TonearmStyle
import com.theneotic.vinyltune.vinyl.model.VinylDeckConfig
import com.theneotic.vinyltune.vinyl.model.VinylGraphicsTier
import com.theneotic.vinyltune.vinyl.model.VinylPressing
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import com.theneotic.vinyltune.vinyl.shader.VinylShaders
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 1000x Modular Digital Turntable supporting:
 * - 6 plinth styles (incl. beat-pulsing `NEON_ARTIST_LED`)
 * - 3 platters (Opaque Black, Frosted Acrylic, Clear Glass Belt)
 * - 7 auto-colored vinyl pressings (incl. `LIQUID_FILLED` AGSL slosh & `PICTURE_DISC`)
 * - 3 pivoting tonearms + 5 counterweights
 * - Motor brake spin-down torque (`1.0x -> 0.0x`), stroboscope rim dots, dead-wax etching
 * - Gyroscope bowtie sheen (`TYPE_ROTATION_VECTOR`) + Accelerometer gravity slosh
 * - Lifecycle-aware animation loop pausing immediately when backgrounded
 * - Zero-GC 60/120fps stylus particle FX (`StylusEffectsEngine`)
 */
@Composable
fun CustomVinylTurntable(
    config: VinylDeckConfig,
    palette: VinylPaletteColors,
    isPlaying: Boolean,
    progress: Float,
    title: String,
    artist: String,
    artworkBitmap: Bitmap? = null,
    audioEnergy: Float = 0.35f,
    playCount: Int = 0,
    graphicsTier: VinylGraphicsTier = VinylGraphicsTier.PRO_AGSL_1000X,
    onTogglePlay: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember { mutableFloatStateOf(1f) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> 1f
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> 0f
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Gyroscope & Accelerometer readings for anisotropic sheen & liquid slosh
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var gravX by remember { mutableFloatStateOf(0f) }
    var gravY by remember { mutableFloatStateOf(1f) }

    val useProAgsl = graphicsTier == VinylGraphicsTier.PRO_AGSL_1000X && VinylShaders.isAgslAvailable()

    DisposableEffect(context, useProAgsl, isResumed) {
        if (!useProAgsl || isResumed < 0.5f) {
            return@DisposableEffect onDispose {}
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    tiltX = (event.values.getOrNull(1) ?: 0f).coerceIn(-0.8f, 0.8f)
                    tiltY = (event.values.getOrNull(0) ?: 0f).coerceIn(-0.8f, 0.8f)
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    gravX = ((event.values.getOrNull(0) ?: 0f) / 9.81f).coerceIn(-1f, 1f)
                    gravY = ((event.values.getOrNull(1) ?: 9.81f) / 9.81f).coerceIn(-1f, 1f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        rotSensor?.let { sm?.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm?.unregisterListener(listener) }
    }

    // Motor brake torque simulation: spins down smoothly rather than snapping frozen
    val motorSpeed by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (isPlaying) tween(450) else tween(1100),
        label = "motorBrake",
    )
    // Tonearm swing onto/off record
    val armDrop by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "armDrop",
    )

    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var elapsedTime by remember { mutableFloatStateOf(0f) }
    var lastFrameNanos by remember { mutableLongStateOf(0L) }
    val fxEngine = remember { StylusEffectsEngine() }

    val grooveShader = remember(useProAgsl) {
        if (useProAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { VinylShaders.createGrooveShader() }.getOrNull()
        } else null
    }
    val liquidShader = remember(useProAgsl) {
        if (useProAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { VinylShaders.createLiquidShader() }.getOrNull()
        } else null
    }

    // Lifecycle-paused animation loop (zero CPU/GPU burn when backgrounded)
    LaunchedEffect(isResumed, isPlaying, motorSpeed > 0.01f, config.stylusEffect) {
        lastFrameNanos = 0L
        while (isResumed > 0.5f && (isPlaying || motorSpeed > 0.01f)) {
            withFrameNanos { nanos ->
                val dt = if (lastFrameNanos == 0L) 0.016f else ((nanos - lastFrameNanos) / 1e9f).coerceIn(0f, 0.05f)
                lastFrameNanos = nanos
                // 33.3 RPM = 200 deg/sec; scale softly for visual readability (~54 deg/sec)
                rotationDeg = (rotationDeg + 54f * motorSpeed * dt) % 360f
                elapsedTime += dt
            }
        }
    }

    val patinaFactor = if (config.enablePatina) (playCount.coerceAtMost(50) / 50f) else 0f

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.04f)
            .clip(RoundedCornerShape(22.dp))
            .shadow(16.dp, RoundedCornerShape(22.dp))
            .pointerInput(onTogglePlay) {
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTogglePlay?.invoke()
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val deckWidth = constraints.maxWidth.toFloat()
        val deckHeight = constraints.maxHeight.toFloat()
        val center = Offset(deckWidth * 0.44f, deckHeight * 0.51f)
        val recordRadius = minOf(deckWidth, deckHeight) * 0.405f

        val armPivot = Offset(deckWidth * 0.84f, deckHeight * 0.24f)
        val restAngle = 14f
        val engagedAngle = 31f + progress.coerceIn(0f, 1f) * 18f
        val currentArmAngle = restAngle + (engagedAngle - restAngle) * armDrop
        val armLen = recordRadius * 1.18f
        val armRad = Math.toRadians((90f + currentArmAngle).toDouble())
        val needlePos = Offset(
            x = armPivot.x + (cos(armRad) * armLen).toFloat(),
            y = armPivot.y + (sin(armRad) * armLen).toFloat(),
        )

        LaunchedEffect(elapsedTime, isPlaying) {
            fxEngine.step(
                dt = 0.016f,
                isPlaying = isPlaying,
                needlePos = needlePos,
                center = center,
                effect = config.stylusEffect,
                energy = audioEnergy,
            )
        }

        // Layer 1 + 2 + 3 + 4 drawn cleanly on hardware-accelerated Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPlinth(config.plinthStyle, palette, audioEnergy, isPlaying)
            drawPlatter(config.platterStyle, center, recordRadius * 1.05f, rotationDeg, palette)

            // Rotating vinyl wax disc
            withTransform({ rotate(degrees = rotationDeg, pivot = center) }) {
                drawVinylDisc(
                    pressing = config.vinylPressing,
                    center = center,
                    radius = recordRadius,
                    palette = palette,
                    patina = patinaFactor,
                )
                // Micro grooves
                var r = recordRadius * 0.36f
                while (r < recordRadius * 0.96f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.22f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.05f),
                    )
                    r += 5.5f
                }
            }

            // Optional AGSL Liquid-Filled slosh overlay
            if (config.vinylPressing == VinylPressing.LIQUID_FILLED &&
                liquidShader != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                liquidShader.setFloatUniform("uSize", size.width, size.height)
                liquidShader.setFloatUniform("uTime", elapsedTime)
                liquidShader.setFloatUniform("uGravity", gravX, gravY)
                liquidShader.setFloatUniform("uLiquidA", palette.dominant.red, palette.dominant.green, palette.dominant.blue, 1f)
                liquidShader.setFloatUniform("uLiquidB", palette.secondary.red, palette.secondary.green, palette.secondary.blue, 1f)
                liquidShader.setFloatUniform("uEnergy", audioEnergy)
                drawCircle(
                    brush = ShaderBrush(liquidShader as Shader),
                    radius = recordRadius * 0.96f,
                    center = center,
                )
            }

            // AGSL Anisotropic bowtie sheen (or crisp 2D fallback)
            if (grooveShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                grooveShader.setFloatUniform("uSize", size.width, size.height)
                grooveShader.setFloatUniform("uAngle", Math.toRadians(rotationDeg.toDouble()).toFloat())
                grooveShader.setFloatUniform("uTilt", tiltX, tiltY)
                grooveShader.setFloatUniform("uDomColor", palette.dominant.red, palette.dominant.green, palette.dominant.blue, 1f)
                grooveShader.setFloatUniform("uSecColor", palette.secondary.red, palette.secondary.green, palette.secondary.blue, 1f)
                grooveShader.setFloatUniform("uEnergy", audioEnergy)
                grooveShader.setFloatUniform("uPatina", patinaFactor)
                drawCircle(
                    brush = ShaderBrush(grooveShader as Shader),
                    radius = recordRadius,
                    center = center,
                )
            } else {
                // Crisp 2D bowtie highlight fallback
                val sheenSweep = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.12f to Color.White.copy(alpha = 0.18f),
                    0.22f to Color.Transparent,
                    0.62f to Color.White.copy(alpha = 0.16f),
                    0.74f to Color.Transparent,
                    1f to Color.Transparent,
                    center = center,
                )
                drawCircle(brush = sheenSweep, radius = recordRadius * 0.98f, center = center)
            }

            // Center label ring & spindle
            drawCircle(color = palette.labelBg, radius = recordRadius * 0.31f, center = center)
            drawCircle(
                color = palette.secondary.copy(alpha = 0.72f),
                radius = recordRadius * 0.31f,
                center = center,
                style = Stroke(width = 2.5f),
            )
            drawCircle(color = Color(0xFFDADADA), radius = recordRadius * 0.036f, center = center)
            drawCircle(color = Color(0xFF1A1A1A), radius = recordRadius * 0.015f, center = center)

            // Stylus contact FX layer
            with(fxEngine) {
                draw(
                    effect = config.stylusEffect,
                    needlePos = needlePos,
                    palette = palette,
                    energy = audioEnergy,
                )
            }

            // Pivoting Tonearm + Counterweight
            drawTonearm(
                tonearm = config.tonearmStyle,
                counterweight = config.counterweightStyle,
                pivot = armPivot,
                needlePos = needlePos,
                palette = palette,
                isPlaying = isPlaying,
            )

            // Subtle start/stop chrome button
            val btnPos = Offset(size.width * 0.86f, size.height * 0.84f)
            drawCircle(color = Color(0xFF2B2825), radius = 19f, center = btnPos)
            drawCircle(
                color = if (isPlaying) palette.glow else Color(0xFFB5B0A8),
                radius = 15f,
                center = btnPos,
                style = Stroke(width = 2.2f),
            )
            drawCircle(
                color = if (isPlaying) palette.glow else Color(0xFF6B655F),
                radius = 5f,
                center = btnPos,
            )
        }

        // Center album artwork thumbnail (for Picture Disc & classic label art)
        val labelDp = (minOf(maxWidth, maxHeight) * 0.24f)
        if (artworkBitmap != null && !artworkBitmap.isRecycled) {
            Image(
                bitmap = artworkBitmap.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = maxWidth * 0.44f - labelDp / 2f, top = maxHeight * 0.51f - labelDp / 2f)
                    .size(labelDp)
                    .clip(CircleShape)
                    .border(1.5.dp, palette.secondary.copy(alpha = 0.65f), CircleShape),
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = maxWidth * 0.44f - labelDp / 2f, top = maxHeight * 0.51f - labelDp / 2f)
                    .size(labelDp)
                    .clip(CircleShape)
                    .background(palette.labelBg.copy(alpha = 0.92f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.6f), CircleShape)
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = title.take(16).uppercase(),
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = artist.take(16),
                    color = palette.secondary,
                    fontSize = 7.sp,
                    fontStyle = FontStyle.Italic,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.weight(1f))
            }
        }

        // Dead-wax etched artist signature hint
        if (config.enableDeadWaxSignature && artist.isNotBlank()) {
            Text(
                text = "etched • $artist",
                color = palette.secondary.copy(alpha = 0.42f),
                fontSize = 8.sp,
                fontStyle = FontStyle.Italic,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 8.dp),
            )
        }

        // Pitch slider cosmetic indicator on right side
        if (config.showPitchSlider) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp, top = 44.dp)
                    .size(width = 14.dp, height = 74.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x55000000))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFFD4A35A)),
                )
            }
        }
    }
}

private fun DrawScope.drawPlinth(
    style: PlinthStyle,
    palette: VinylPaletteColors,
    energy: Float,
    isPlaying: Boolean,
) {
    val bgBrush = when (style) {
        PlinthStyle.WALNUT_WOOD -> Brush.linearGradient(
            listOf(Color(0xFF4B2E1E), Color(0xFF331D12), Color(0xFF28160E))
        )
        PlinthStyle.BAMBOO_WOOD -> Brush.linearGradient(
            listOf(Color(0xFFAA8455), Color(0xFF8C693F), Color(0xFF70522E))
        )
        PlinthStyle.MATTE_BLACK -> Brush.linearGradient(
            listOf(Color(0xFF1E1E20), Color(0xFF141416), Color(0xFF0E0E10))
        )
        PlinthStyle.BRUSHED_ALUMINUM_DJ -> Brush.linearGradient(
            listOf(Color(0xFFBDC3CA), Color(0xFF9198A0), Color(0xFFAEB5BC))
        )
        PlinthStyle.MINIMAL_WHITE -> Brush.linearGradient(
            listOf(Color(0xFFF3F2EE), Color(0xFFE3E0D8), Color(0xFFD9D5CC))
        )
        PlinthStyle.NEON_ARTIST_LED -> Brush.linearGradient(
            listOf(Color(0xFF121013), Color(0xFF0A090B), Color(0xFF161015))
        )
    }
    drawRect(brush = bgBrush, size = size)

    // Wood grain lines
    if (style == PlinthStyle.WALNUT_WOOD || style == PlinthStyle.BAMBOO_WOOD) {
        var y = 12f
        val grainColor = if (style == PlinthStyle.WALNUT_WOOD) Color(0x1E000000) else Color(0x185B3C14)
        while (y < size.height) {
            drawLine(grainColor, Offset(0f, y), Offset(size.width, y + 4f), strokeWidth = 1.5f)
            y += 18f
        }
    }

    // Beat-pulsing Neon Artist LED border frame
    if (style == PlinthStyle.NEON_ARTIST_LED) {
        val pulse = if (isPlaying) (0.55f + energy * 0.45f).coerceIn(0f, 1f) else 0.25f
        val pad = 16f
        drawRoundRect(
            color = palette.glow.copy(alpha = pulse * 0.35f),
            topLeft = Offset(pad - 4f, pad - 4f),
            size = Size(size.width - (pad - 4f) * 2, size.height - (pad - 4f) * 2),
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 14f),
        )
        drawRoundRect(
            color = palette.glow.copy(alpha = pulse),
            topLeft = Offset(pad, pad),
            size = Size(size.width - pad * 2, size.height - pad * 2),
            cornerRadius = CornerRadius(20f, 20f),
            style = Stroke(width = 4f),
        )
    }
}

private fun DrawScope.drawPlatter(
    style: PlatterStyle,
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    palette: VinylPaletteColors,
) {
    when (style) {
        PlatterStyle.OPAQUE_BLACK -> {
            drawCircle(color = Color(0xFF141416), radius = radius, center = center)
        }
        PlatterStyle.FROSTED_ACRYLIC -> {
            drawCircle(color = Color(0x44FFFFFF), radius = radius, center = center)
            drawCircle(
                color = palette.glow.copy(alpha = 0.25f),
                radius = radius,
                center = center,
                style = Stroke(width = 4f),
            )
        }
        PlatterStyle.CLEAR_GLASS_WITH_BELT -> {
            drawCircle(color = Color(0x28D8F3FF), radius = radius, center = center)
            // Drive belt loop to small pulley
            val pulley = Offset(center.x - radius * 0.92f, center.y - radius * 0.72f)
            drawLine(Color(0xAA222222), pulley, Offset(center.x, center.y - radius * 0.85f), strokeWidth = 5f)
            drawCircle(Color(0xFFB8A378), radius = 14f, center = pulley)
        }
    }

    // Stroboscope rim dots synced to turntable rotation
    val dotCount = 36
    val dotRad = radius * 0.96f
    val rotRad = Math.toRadians(rotationDeg.toDouble())
    for (i in 0 until dotCount) {
        val a = rotRad + (i * 2.0 * PI / dotCount)
        val dx = center.x + (cos(a) * dotRad).toFloat()
        val dy = center.y + (sin(a) * dotRad).toFloat()
        drawCircle(
            color = if (i % 3 == 0) Color(0xFFD8D8DC).copy(alpha = 0.72f) else Color(0x66B0B0B6),
            radius = if (i % 3 == 0) 2.5f else 1.6f,
            center = Offset(dx, dy),
        )
    }
}

private fun DrawScope.drawVinylDisc(
    pressing: VinylPressing,
    center: Offset,
    radius: Float,
    palette: VinylPaletteColors,
    patina: Float,
) {
    when (pressing) {
        VinylPressing.CLASSIC_BLACK -> {
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF1E1E20), Color(0xFF0A0A0C)), center = center, radius = radius),
                radius = radius,
                center = center,
            )
        }
        VinylPressing.AUTO_SOLID -> {
            drawCircle(
                brush = Brush.radialGradient(listOf(palette.dominant, palette.labelBg), center = center, radius = radius),
                radius = radius,
                center = center,
            )
        }
        VinylPressing.AUTO_SPLATTER -> {
            drawCircle(
                brush = Brush.radialGradient(listOf(palette.dominant.copy(alpha = 0.9f), Color(0xFF141110)), center = center, radius = radius),
                radius = radius,
                center = center,
            )
            for (i in 0 until 18) {
                val angle = i * (2.0 * PI / 18.0) + (i % 3) * 0.12
                val path = Path().apply {
                    moveTo(center.x, center.y)
                    val rOuter = radius * (0.68f + (i % 4) * 0.08f)
                    lineTo(center.x + (cos(angle - 0.04) * rOuter).toFloat(), center.y + (sin(angle - 0.04) * rOuter).toFloat())
                    lineTo(center.x + (cos(angle + 0.05) * rOuter).toFloat(), center.y + (sin(angle + 0.05) * rOuter).toFloat())
                    close()
                }
                drawPath(path, color = (if (i % 2 == 0) palette.secondary else palette.glow).copy(alpha = 0.62f))
            }
        }
        VinylPressing.AUTO_SPLIT -> {
            drawArc(
                color = palette.dominant,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
            )
            drawArc(
                color = palette.secondary,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
            )
        }
        VinylPressing.TRANSLUCENT_COLORED -> {
            drawCircle(color = palette.dominant.copy(alpha = 0.68f), radius = radius, center = center)
        }
        VinylPressing.LIQUID_FILLED -> {
            drawCircle(
                brush = Brush.radialGradient(listOf(palette.labelBg, palette.dominant.copy(alpha = 0.72f)), center = center, radius = radius),
                radius = radius,
                center = center,
            )
        }
        VinylPressing.PICTURE_DISC -> {
            drawCircle(
                brush = Brush.sweepGradient(listOf(palette.dominant, palette.secondary, palette.glow, palette.dominant), center = center),
                radius = radius,
                center = center,
            )
        }
    }

    if (patina > 0.05f) {
        drawCircle(
            color = Color(0xFFD8C9B2).copy(alpha = patina * 0.14f),
            radius = radius * 0.88f,
            center = center,
            style = Stroke(width = 1.4f),
        )
    }
}

private fun DrawScope.drawTonearm(
    tonearm: TonearmStyle,
    counterweight: CounterweightStyle,
    pivot: Offset,
    needlePos: Offset,
    palette: VinylPaletteColors,
    isPlaying: Boolean,
) {
    val armColor = when (tonearm) {
        TonearmStyle.STRAIGHT_MATTE_BLACK -> Color(0xFF28282B)
        TonearmStyle.METALLIC_S_CURVE -> Color(0xFFD4D8DD)
        TonearmStyle.GOLD_VINTAGE -> Color(0xFFD4AF37)
    }

    val dx = needlePos.x - pivot.x
    val dy = needlePos.y - pivot.y
    val dist = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / dist
    val uy = dy / dist
    val cwPos = Offset(pivot.x - ux * 34f, pivot.y - uy * 34f)

    // Pivot base housing
    drawCircle(color = Color(0xFF1A1918), radius = 32f, center = pivot)
    drawCircle(color = armColor.copy(alpha = 0.7f), radius = 26f, center = pivot, style = Stroke(width = 2.5f))

    // Drop shadow behind arm
    drawLine(Color(0x55000000), Offset(cwPos.x + 4f, cwPos.y + 6f), Offset(needlePos.x + 4f, needlePos.y + 6f), strokeWidth = 10f, cap = StrokeCap.Round)

    // Arm tube (straight or S-curve)
    if (tonearm == TonearmStyle.METALLIC_S_CURVE) {
        val mid1 = Offset(pivot.x + dx * 0.35f + uy * 20f, pivot.y + dy * 0.35f - ux * 20f)
        val mid2 = Offset(pivot.x + dx * 0.70f - uy * 14f, pivot.y + dy * 0.70f + ux * 14f)
        val path = Path().apply {
            moveTo(cwPos.x, cwPos.y)
            cubicTo(mid1.x, mid1.y, mid2.x, mid2.y, needlePos.x, needlePos.y)
        }
        drawPath(path, color = armColor, style = Stroke(width = 8.5f, cap = StrokeCap.Round))
    } else {
        drawLine(armColor, cwPos, needlePos, strokeWidth = 8f, cap = StrokeCap.Round)
    }

    // Counterweight cylinder at rear
    val cwColor = when (counterweight) {
        CounterweightStyle.CHROME_CYLINDER -> Color(0xFFC9CFD6)
        CounterweightStyle.BRASS_RING -> Color(0xFFD4AF37)
        CounterweightStyle.NEON_GLOW -> palette.glow
        CounterweightStyle.CRYSTAL -> Color(0xFFE1F5FE)
        CounterweightStyle.SPINNING_GEAR -> Color(0xFF9E8A6C)
    }
    drawCircle(color = cwColor, radius = 15f, center = cwPos)
    drawCircle(color = Color(0x55000000), radius = 15f, center = cwPos, style = Stroke(width = 2f))

    // Headshell & cartridge
    drawLine(Color(0xFF151517), Offset(needlePos.x - ux * 18f, needlePos.y - uy * 18f), needlePos, strokeWidth = 14f, cap = StrokeCap.Square)
    drawCircle(color = if (isPlaying) palette.glow else Color.White, radius = 3.2f, center = needlePos)
}
