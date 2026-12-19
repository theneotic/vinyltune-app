package com.theneotic.vinyltune.ui.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.max

private const val WAVELENGTH_PER_STROKE = 10f
private const val AMPLITUDE_PER_STROKE = 0.75f
private const val PHASE_SPEED_PER_STROKE = 4f
private val ThumbWidth = 4.dp
private val ThumbHeight = 16.dp
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val StandardDecelerate = CubicBezierEasing(0f, 0f, 0f, 1f)

/**
 * Metrolist-style Squiggly progress scrubber: animated sine-like cubic wave
 * when playing that smoothly flattens when paused or dragging.
 */
@Composable
fun SquigglySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    color: Color,
    isPlaying: Boolean,
    bufferedFraction: Float = value,
    animate: Boolean = true,
    thickness: Dp = 3.5.dp,
    showThumb: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(value) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val displayProgress = if (isDragging) dragValue else value.coerceIn(0f, 1f)

    val flatten = !isPlaying || isDragging
    val heightFraction by animateFloatAsState(
        targetValue = if (flatten) 0f else 1f,
        animationSpec = if (!animate) {
            snap()
        } else if (flatten) {
            tween(durationMillis = 550, easing = StandardDecelerate)
        } else {
            tween(durationMillis = 800, delayMillis = 60, easing = EmphasizedDecelerate)
        },
        label = "squigglyHeight",
    )

    val infinite = rememberInfiniteTransition(label = "squigglyWave")
    val phaseFraction by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (isPlaying && animate && !isDragging) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (WAVELENGTH_PER_STROKE / PHASE_SPEED_PER_STROKE * 1_000f).toInt(),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "squigglyPhase",
    )

    val path = remember { Path() }
    val visiblePath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    onValueChange(frac)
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
                    onDragCancel = {
                        isDragging = false
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragValue = (change.position.x / widthPx).coerceIn(0f, 1f)
                        onValueChange(dragValue)
                    },
                )
            },
    ) {
        val strokeWidth = thickness.toPx()
        val wavelength = strokeWidth * WAVELENGTH_PER_STROKE
        val lineAmplitude = minOf(strokeWidth * AMPLITUDE_PER_STROKE, (size.height - strokeWidth).coerceAtLeast(0f) / 2f)
        val inset = minOf(strokeWidth / 2f, size.width / 2f)
        val trackWidth = (size.width - inset * 2f).coerceAtLeast(0f)
        val playedX = inset + trackWidth * displayProgress
        val bufferedX = inset + trackWidth * bufferedFraction.coerceIn(displayProgress, 1f)
        val waveStart = -phaseFraction * wavelength - wavelength / 2f
        val waveEnd = if (!showThumb) size.width - inset else playedX
        val inactiveColor = color.copy(alpha = color.alpha * 0.30f)
        val clipHeight = lineAmplitude + strokeWidth

        fun amplitudeAt(x: Float): Float {
            val transitionLength = 1.5f * wavelength
            val coeff = if (!showThumb) ((playedX + transitionLength / 2f - x) / transitionLength).coerceIn(0f, 1f) else 1f
            return heightFraction * lineAmplitude * coeff
        }

        path.rewind()
        path.moveTo(waveStart, center.y)
        var x = waveStart
        var sign = 1f
        var currentAmp = amplitudeAt(x)
        while (x < waveEnd) {
            sign = -sign
            val nextX = x + wavelength / 2f
            val midX = x + wavelength / 4f
            val nextAmp = sign * amplitudeAt(nextX)
            path.cubicTo(midX, center.y + currentAmp, midX, center.y + nextAmp, nextX, center.y + nextAmp)
            currentAmp = nextAmp
            x = nextX
        }

        pathMeasure.setPath(path, false)
        val length = pathMeasure.length
        visiblePath.rewind()
        val startDistance = distanceAtX(inset, length) { pathMeasure.getPosition(it).x }
        pathMeasure.getSegment(startDistance, length, visiblePath, true)

        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            if (playedX > inset) {
                clipRect(left = 0f, top = center.y - clipHeight, right = playedX, bottom = center.y + clipHeight) {
                    drawPath(visiblePath, color, style = stroke)
                }
            }
            if (size.width - inset > playedX) {
                drawLine(inactiveColor, Offset(playedX, center.y), Offset(size.width - inset, center.y), strokeWidth, StrokeCap.Round)
            }
            if (bufferedX > playedX) {
                drawLine(color.copy(alpha = color.alpha * 0.38f), Offset(playedX, center.y), Offset(bufferedX, center.y), strokeWidth, StrokeCap.Round)
            }
            if (showThumb) {
                val tw = max(ThumbWidth.toPx(), strokeWidth)
                val th = max(ThumbHeight.toPx(), 2f * (lineAmplitude + strokeWidth))
                drawRoundRect(
                    color = color,
                    topLeft = Offset(playedX - tw / 2f, center.y - th / 2f),
                    size = Size(tw, th),
                    cornerRadius = CornerRadius(tw / 2f),
                )
            }
        }
    }
}

private inline fun distanceAtX(
    x: Float,
    length: Float,
    positionX: (Float) -> Float,
): Float {
    var before = 0f
    var after = length
    repeat(24) {
        val middle = (before + after) / 2f
        if (positionX(middle) < x) before = middle else after = middle
    }
    return after
}
