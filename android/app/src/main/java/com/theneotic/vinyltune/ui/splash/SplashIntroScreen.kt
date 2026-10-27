package com.theneotic.vinyltune.ui.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.delay

import com.theneotic.vinyltune.data.appicon.VinyltuneAppIcon

@Composable
fun SplashIntroScreen(
    activeIcon: VinyltuneAppIcon? = null,
    onAnimationFinished: () -> Unit
) {
    var startAnim by remember { mutableStateOf(false) }

    val iconRes = try {
        val res = activeIcon?.heroDrawableResId ?: activeIcon?.iconDrawableResId ?: R.drawable.app_logo
        if (res != 0 && res != R.mipmap.ic_launcher) res else R.drawable.app_logo
    } catch (_: Exception) {
        R.drawable.app_logo
    }
    val context = LocalContext.current
    val accentColor = remember(activeIcon) {
        try {
            if (!activeIcon?.accentHex.isNullOrBlank()) {
                Color(android.graphics.Color.parseColor(activeIcon.accentHex))
            } else {
                val res = activeIcon?.heroDrawableResId ?: activeIcon?.iconDrawableResId ?: 0
                ColorExtractor.extractColorFromDrawable(context, res) ?: VinylGold
            }
        } catch (_: Exception) {
            VinylGold
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (startAnim) 1f else 0.6f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "logoScale"
    )

    val alpha by animateFloatAsState(
        targetValue = if (startAnim) 1f else 0f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "logoAlpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "vinylSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    LaunchedEffect(Unit) {
        startAnim = true
        // Allow user to admire opening logo, then smoothly transition
        delay(1800)
        onAnimationFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack),
        contentAlignment = Alignment.Center
    ) {
        // Atmospheric radial aura
        Canvas(modifier = Modifier.size(340.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.22f * pulseGlow),
                        accentColor.copy(alpha = 0.08f * pulseGlow),
                        Color.Transparent
                    ),
                    center = center,
                    radius = (size.width / 2).coerceAtLeast(1f)
                )
            )
        }

        // Concentric Vinyl Soundwave Grooves
        Canvas(
            modifier = Modifier
                .size(280.dp)
                .rotate(rotation)
                .alpha(alpha * 0.7f)
        ) {
            val center = Offset(size.width / 2, size.height / 2)
            val rings = listOf(0.40f, 0.55f, 0.70f, 0.85f, 0.98f)
            rings.forEach { ratio ->
                drawCircle(
                    color = BorderSubtle.copy(alpha = 0.35f),
                    radius = (size.width / 2) * ratio,
                    center = center,
                    style = Stroke(width = 1.2f)
                )
            }
        }

        // Center Logo container - Mathematically centered in the concentric rings, no text/subtitle
        Box(
            modifier = Modifier
                .size(136.dp)
                .scale(scale)
                .alpha(alpha)
                .shadow(
                    elevation = 28.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = accentColor,
                    spotColor = accentColor
                )
                .clip(RoundedCornerShape(32.dp))
                .background(PureBlack),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = activeIcon?.title ?: "Vinyltune Logo",
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
