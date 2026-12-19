package com.theneotic.vinyltune.ui.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import com.theneotic.vinyltune.ui.theme.PureBlack
import com.theneotic.vinyltune.ui.theme.VinylDiscStyle
import com.theneotic.vinyltune.ui.theme.VinylGold

/**
 * Authentic Vinyl Turntable component:
 * Features a square album jacket cover sleeve with a realistic vinyl disc emerging
 * from behind the jacket that continuously spins when audio is playing.
 */
@Composable
fun VinylTurntable(
    coverUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 270.dp
) {
    // Disc continuous rotation when playing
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

    // Disc horizontal emergence animation: slides out further (+58dp) when playing
    val discOffsetAnim by animateDpAsState(
        targetValue = if (isPlaying) 58.dp else 42.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "discSlide"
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

    val jacketSize = size * 0.88f
    val discSize = size * 0.84f
    val appearance = LocalAppearance.current
    val jacketCornerDp = appearance.customCornerRadiusDp.coerceIn(0, 28).dp
    val effectiveSpin = isPlaying && !appearance.reduceAnimation

    val discBaseColor = when (appearance.vinylDiscStyle) {
        VinylDiscStyle.CLASSIC_BLACK -> Color(0xFF111114)
        VinylDiscStyle.TRANSLUCENT_GOLD -> Color(0xFF8C5A08).copy(alpha = 0.88f)
        VinylDiscStyle.FROSTED_GLASS -> Color(0xFFD8DEE9).copy(alpha = 0.28f)
        VinylDiscStyle.PICTURE_DISC -> Color(0xFF181A20)
    }
    val grooveColor = when (appearance.vinylDiscStyle) {
        VinylDiscStyle.TRANSLUCENT_GOLD -> Color(0xFFD49B2A).copy(alpha = 0.55f)
        VinylDiscStyle.FROSTED_GLASS -> Color.White.copy(alpha = 0.25f)
        else -> Color(0xFF26262D).copy(alpha = 0.65f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(size + 20.dp),
        contentAlignment = Alignment.Center
    ) {
        // Inner container centering both the sleeve and emerging vinyl
        Box(
            modifier = Modifier
                .width(size + 64.dp)
                .height(size),
            contentAlignment = Alignment.CenterStart
        ) {
            // ==========================================
            // 1. BEHIND: Emerging & Rotating Vinyl Disc
            // ==========================================
            Box(
                modifier = Modifier
                    .offset(x = discOffsetAnim)
                    .align(Alignment.Center)
                    .size(discSize)
                    .shadow(
                        elevation = 20.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black.copy(alpha = 0.6f)
                    )
                    .clip(CircleShape)
                    .background(discBaseColor)
                    .rotate(if (effectiveSpin) rotation else 0f),
                contentAlignment = Alignment.Center
            ) {
                if (appearance.vinylDiscStyle == VinylDiscStyle.PICTURE_DISC && !coverUrl.isNullOrBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(coverUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Vinyl grooves & specular sheen
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (this.size.width <= 0f || this.size.height <= 0f) return@Canvas
                    val center = Offset(this.size.width / 2, this.size.height / 2)
                    val maxRadius = (this.size.width / 2).coerceAtLeast(1f)

                    // Concentric micro-grooves
                    val grooveRatios = listOf(
                        0.44f, 0.48f, 0.52f, 0.56f, 0.60f, 0.64f, 0.68f, 0.72f, 0.76f, 0.80f, 0.84f, 0.88f, 0.92f, 0.96f
                    )
                    grooveRatios.forEach { ratio ->
                        drawCircle(
                            color = grooveColor,
                            radius = maxRadius * ratio,
                            center = center,
                            style = Stroke(width = 1.0f)
                        )
                    }

                    // Specular Light Sheen sweep (dynamic highlights on grooves)
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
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
                                Color.White.copy(alpha = 0.12f),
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

                // Center Album Label (Thumbnail)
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

            // ==========================================
            // 2. IN FRONT: Square Album Jacket Cover Sleeve
            // ==========================================
            Box(
                modifier = Modifier
                    .offset(x = (-16).dp)
                    .align(Alignment.CenterStart)
                    .size(jacketSize)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(jacketCornerDp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black.copy(alpha = 0.5f)
                    )
                    .clip(RoundedCornerShape(jacketCornerDp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(jacketCornerDp)),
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
                        contentDescription = "Album Sleeve",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                }

                // Sleeve cardboard opening right shadow (subtle inside pocket depth)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(10.dp)
                        .align(Alignment.CenterEnd)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.35f)
                                )
                            )
                        )
                )
            }

            // ==========================================
            // 3. Tonearm Needle Assembly
            // ==========================================
            if (appearance.showTonearm) {
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (20).dp, y = (-10).dp)
                        .size(width = 72.dp, height = 120.dp)
                        .rotate(tonearmAngle)
                ) {
                    val canvasW = drawContext.size.width
                    val canvasH = drawContext.size.height
                    if (canvasW <= 0f || canvasH <= 0f) return@Canvas
                    val pivotX = (canvasW - 16.dp.toPx()).coerceAtLeast(0f)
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
    }
}
