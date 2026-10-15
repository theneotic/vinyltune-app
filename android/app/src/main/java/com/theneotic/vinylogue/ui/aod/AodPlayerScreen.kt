package com.theneotic.vinylogue.ui.aod

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AodPlayerScreen(
    title: String,
    artist: String,
    isPlaying: Boolean,
    onDismissAod: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Current time
    var currentTime by remember { mutableStateOf("") }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = timeFormat.format(Date())
            delay(1000)
        }
    }

    // Anti-burn-in pixel shifter: shifts elements by -6 to +6 pixels periodically
    val pixelShiftX = remember { Animatable(0f) }
    val pixelShiftY = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60000) // Shift every 1 minute
            val targetX = (-6..6).random().toFloat()
            val targetY = (-6..6).random().toFloat()
            pixelShiftX.animateTo(targetX, tween(3000))
            pixelShiftY.animateTo(targetY, tween(3000))
        }
    }

    // Vinyl rotation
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onDismissAod),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .offset(x = pixelShiftX.value.dp, y = pixelShiftY.value.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Clock
            Text(
                text = currentTime,
                fontSize = 48.sp,
                fontWeight = FontWeight.Light,
                color = Color.White.copy(alpha = 0.85f),
                letterSpacing = 2.sp
            )

            // Minimalist Spinning Vinyl Silhouette
            Box(
                modifier = Modifier.size(160.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val r = size.width / 2

                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = r,
                        center = center
                    )

                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    for (groove in 24..70 step 8) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.04f),
                            radius = groove.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // Spindle Hole
                    drawCircle(
                        color = Color.White.copy(alpha = 0.5f),
                        radius = 8.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            // Track info
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.ifBlank { "Vinylogue" },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.75f)
                )
                Text(
                    text = artist.ifBlank { "Ambient Turntable" },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.45f)
                )
            }

            Text(
                text = "Tap to awaken",
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.3f),
                letterSpacing = 1.sp
            )
        }
    }
}
