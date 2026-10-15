package com.theneotic.vinylogue.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.theneotic.vinylogue.ui.theme.PureBlack
import com.theneotic.vinylogue.ui.theme.VinylGold

@Composable
fun VinylTurntable(
    coverUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 260.dp
) {
    // Disc rotation with inertial damping
    val infiniteTransition = rememberInfiniteTransition(label = "discSpinTransition")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "discRotation"
    )

    // Tonearm angle: rests at -32 degrees when paused, drops onto record at -6 degrees when playing
    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) -6f else -32f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "tonearmAngle"
    )

    Box(
        modifier = modifier
            .size(size)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        // 1. Vinyl Record Disc (Shadow & Body)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 20.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black,
                    spotColor = VinylGold.copy(alpha = 0.3f)
                )
                .clip(CircleShape)
                .background(Color(0xFF111114))
                .rotate(if (isPlaying) rotation else 0f),
            contentAlignment = Alignment.Center
        ) {
            // Vinyl grooves & specular sheen
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2, this.size.height / 2)
                val maxRadius = this.size.width / 2

                // Concentric micro-grooves
                val grooveRatios = listOf(
                    0.44f, 0.48f, 0.52f, 0.56f, 0.60f, 0.64f, 0.68f, 0.72f, 0.76f, 0.80f, 0.84f, 0.88f, 0.92f, 0.96f
                )
                grooveRatios.forEach { ratio ->
                    drawCircle(
                        color = Color(0xFF24242A).copy(alpha = 0.55f),
                        radius = maxRadius * ratio,
                        center = center,
                        style = Stroke(width = 1.0f)
                    )
                }

                // Specular Light Sheen sweep
                drawArc(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius
                    ),
                    startAngle = 35f,
                    sweepAngle = 45f,
                    useCenter = true
                )
                drawArc(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius
                    ),
                    startAngle = 215f,
                    sweepAngle = 45f,
                    useCenter = true
                )
            }

            // 2. Center Album Label (Thumbnail)
            Box(
                modifier = Modifier
                    .fillMaxSize(0.38f)
                    .clip(CircleShape)
                    .border(2.dp, Color(0xFF222228), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (!coverUrl.isNullOrBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            ImageRequest.Builder(LocalContext.current)
                                .data(coverUrl)
                                .crossfade(true)
                                .build()
                        ),
                        contentDescription = "Vinyl Label",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(VinylGold, Color(0xFF22222A))
                                )
                            )
                    )
                }

                // Spindle Hole
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(PureBlack)
                        .border(1.dp, Color(0xFF555560), CircleShape)
                )
            }
        }

        // 3. Tonearm Needle Assembly
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (14).dp, y = (-12).dp)
                .size(width = 72.dp, height = 120.dp)
                .rotate(tonearmAngle)
        ) {
            val canvasW = drawContext.size.width
            val canvasH = drawContext.size.height
            val pivotX = canvasW - 16.dp.toPx()
            val pivotY = 16.dp.toPx()

            // Tonearm Pivot base
            drawCircle(
                color = Color(0xFF3A3A44),
                radius = 12.dp.toPx(),
                center = Offset(pivotX, pivotY)
            )
            drawCircle(
                color = VinylGold,
                radius = 5.dp.toPx(),
                center = Offset(pivotX, pivotY)
            )

            // Tonearm metal rod
            val stylusX = 8.dp.toPx()
            val stylusY = canvasH - 12.dp.toPx()

            drawLine(
                color = Color(0xFFB0B0C0),
                start = Offset(pivotX, pivotY),
                end = Offset(stylusX + 10.dp.toPx(), stylusY - 14.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Needle Cartridge
            drawLine(
                color = VinylGold,
                start = Offset(stylusX + 10.dp.toPx(), stylusY - 14.dp.toPx()),
                end = Offset(stylusX, stylusY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
