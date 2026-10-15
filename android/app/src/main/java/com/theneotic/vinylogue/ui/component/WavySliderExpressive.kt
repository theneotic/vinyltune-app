package com.theneotic.vinylogue.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.theneotic.vinylogue.ui.theme.BorderSubtle
import com.theneotic.vinylogue.ui.theme.VinylGold
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun WavySliderExpressive(
    value: Float, // 0.0f to 1.0f
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    activeColor: Color = VinylGold,
    inactiveColor: Color = BorderSubtle
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableStateOf(value) }

    val currentProgress = if (isDragging) dragProgress else value

    val infiniteTransition = rememberInfiniteTransition(label = "waveShift")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val newProgress = (offset.x / size.width).coerceIn(0f, 1f)
                    onValueChange(newProgress)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChange(dragProgress)
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val width = size.width
            val centerY = size.height / 2
            val activeWidth = width * currentProgress

            // 1. Inactive Track (straight smooth line)
            drawLine(
                color = inactiveColor.copy(alpha = 0.5f),
                start = Offset(activeWidth, centerY),
                end = Offset(width, centerY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 2. Active Track (Expressive Wavy sine or straight when paused/dragging)
            if (isPlaying && !isDragging && activeWidth > 10f) {
                val wavePath = Path()
                wavePath.moveTo(0f, centerY)

                val waveLength = 32.dp.toPx()
                val waveAmplitude = 4.dp.toPx()

                var x = 0f
                while (x <= activeWidth) {
                    val angle = (x / waveLength) * (2 * PI).toFloat() + wavePhase
                    val y = centerY + sin(angle) * waveAmplitude
                    wavePath.lineTo(x, y)
                    x += 3f
                }

                drawPath(
                    path = wavePath,
                    color = activeColor,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            } else {
                drawLine(
                    color = activeColor,
                    start = Offset(0f, centerY),
                    end = Offset(activeWidth, centerY),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 3. Thumb Knob with Glow
            drawCircle(
                color = activeColor.copy(alpha = 0.25f),
                radius = 12.dp.toPx(),
                center = Offset(activeWidth, centerY)
            )
            drawCircle(
                color = activeColor,
                radius = 6.dp.toPx(),
                center = Offset(activeWidth, centerY)
            )
        }
    }
}
