package com.theneotic.vinyltune.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

/**
 * Metrolist-inspired Metro Rail scrubber: sleek rail with a crisp, zero-asset
 * vector metro train gliding across playback progress.
 */
@Composable
fun MetroSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    color: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val progress = (if (isDragging) dragValue else value).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragValue = (offset.x / widthPx).coerceIn(0f, 1f)
                        onValueChange(dragValue)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragValue = (change.position.x / widthPx).coerceIn(0f, 1f)
                        onValueChange(dragValue)
                    },
                )
            },
    ) {
        val railY = size.height - 9.dp.toPx()
        val trackThick = 4.dp.toPx()
        val inset = trackThick / 2f
        val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
        val headX = inset + trackWidth * progress

        // Rail base + sleepers
        drawLine(color.copy(alpha = 0.25f), Offset(inset, railY), Offset(size.width - inset, railY), trackThick, StrokeCap.Round)
        val sleeperStep = 14.dp.toPx()
        var sx = inset
        while (sx < size.width - inset) {
            drawLine(color.copy(alpha = 0.16f), Offset(sx, railY + 3.dp.toPx()), Offset(sx, railY + 6.dp.toPx()), 1.5.dp.toPx())
            sx += sleeperStep
        }
        // Active rail
        if (headX > inset) {
            drawLine(color, Offset(inset, railY), Offset(headX, railY), trackThick, StrokeCap.Round)
        }

        // Vector train cars clipped to played region
        val carH = 12.dp.toPx()
        val carW = 22.dp.toPx()
        val gap = 3.dp.toPx()
        val carTop = railY - carH - 3.dp.toPx()
        clipRect(left = 0f, top = 0f, right = headX + 2.dp.toPx(), bottom = size.height) {
            var cx = headX - carW
            var carIdx = 0
            while (cx + carW > 0f && carIdx < 3) {
                val radius = CornerRadius(if (carIdx == 0) 5.dp.toPx() else 2.5.dp.toPx(), 3.dp.toPx())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(cx, carTop),
                    size = Size(carW, carH),
                    cornerRadius = radius,
                )
                // Windows
                val winColor = Color.Black.copy(alpha = 0.45f)
                for (w in 0..2) {
                    val wx = cx + 3.dp.toPx() + w * 5.5.dp.toPx()
                    drawRoundRect(
                        color = winColor,
                        topLeft = Offset(wx, carTop + 3.dp.toPx()),
                        size = Size(3.5.dp.toPx(), 4.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx()),
                    )
                }
                // Headlight on lead car
                if (carIdx == 0 && isPlaying) {
                    drawCircle(Color.White.copy(alpha = 0.9f), 1.8.dp.toPx(), Offset(headX - 2.dp.toPx(), carTop + carH - 3.dp.toPx()))
                }
                cx -= (carW + gap)
                carIdx++
            }
        }
    }
}
