package com.theneotic.vinyltune.ui.miniplayer

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MiniPlayer(
    currentSong: SongEntity?,
    isPlaying: Boolean,
    progressFraction: Float,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onExpandPlayer: () -> Unit,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (currentSong == null) return

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current
    val isGlowEnabled = appearance.miniPlayerGlowEnabled &&
        appearance.miniPlayerStyle != MiniPlayerStyle.MINIMAL_CLEAN &&
        appearance.baseDesignLanguage != BaseDesignLanguage.FLAT_MINIMAL
    val miniHeight = when (appearance.miniPlayerStyle) {
        MiniPlayerStyle.COMPACT_BAR -> 54.dp
        MiniPlayerStyle.EDGE_PEEK -> 52.dp
        MiniPlayerStyle.EXPANDABLE_DRAWER -> 70.dp
        MiniPlayerStyle.FULL_WIDTH_WAVEFORM -> 68.dp
        MiniPlayerStyle.BC_GLASS_PILL -> 58.dp
        MiniPlayerStyle.AT_CIRCULAR_WAVY -> 62.dp
        MiniPlayerStyle.ML_EXPRESSIVE_COOKIE -> 66.dp
        else -> 64.dp
    }
    val miniCorner = when (appearance.miniPlayerStyle) {
        MiniPlayerStyle.MINIMAL_CLEAN -> 16.dp
        MiniPlayerStyle.EXPANDABLE_DRAWER -> 24.dp
        MiniPlayerStyle.FULL_WIDTH_WAVEFORM -> 14.dp
        MiniPlayerStyle.BC_GLASS_PILL -> 30.dp
        MiniPlayerStyle.AT_CIRCULAR_WAVY -> 20.dp
        MiniPlayerStyle.ML_EXPRESSIVE_COOKIE -> 26.dp
        else -> 32.dp
    }
    val outerHorizontalPad = when (appearance.miniPlayerStyle) {
        MiniPlayerStyle.FULL_WIDTH_WAVEFORM -> 4.dp
        MiniPlayerStyle.BC_GLASS_PILL -> 12.dp
        else -> 12.dp
    }
    val edgeBiasPad = if (appearance.miniPlayerStyle == MiniPlayerStyle.EDGE_PEEK) 52.dp else 0.dp
    val primaryColor = MaterialTheme.colorScheme.primary

    val offsetXAnimatable = remember { Animatable(0f) }
    val offsetYAnimatable = remember { Animatable(0f) }
    var totalDragX by remember { mutableFloatStateOf(0f) }
    var totalDragY by remember { mutableFloatStateOf(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "vinylSpin")
    val spinningRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val playPauseScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.05f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playScale"
    )

    val isGlassMini = appearance.baseDesignLanguage == BaseDesignLanguage.FROSTED_GLASS ||
        appearance.miniPlayerStyle == MiniPlayerStyle.BC_GLASS_PILL
    val isLightMini = appearance.themeMode == ThemeMode.LIGHT
    val miniShape = if (isGlassMini) com.theneotic.vinyltune.ui.component.ContinuousCornerShape(50) else RoundedCornerShape(miniCorner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = outerHorizontalPad + edgeBiasPad, end = outerHorizontalPad, top = 4.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = offsetXAnimatable.value.roundToInt(),
                        y = offsetYAnimatable.value.roundToInt()
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            totalDragX = 0f
                            totalDragY = 0f
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetXAnimatable.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                offsetYAnimatable.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalDragX += dragAmount.x
                            totalDragY += dragAmount.y
                            if (totalDragY > 15f && abs(totalDragY) > abs(totalDragX) * 0.8f) {
                                scope.launch {
                                    offsetYAnimatable.snapTo((offsetYAnimatable.value + dragAmount.y).coerceAtLeast(0f))
                                }
                            } else if (appearance.swipeToSkipEnabled && abs(totalDragX) > abs(totalDragY)) {
                                scope.launch {
                                    offsetXAnimatable.snapTo(offsetXAnimatable.value + dragAmount.x * 0.7f)
                                }
                            }
                        },
                        onDragEnd = {
                            if (offsetYAnimatable.value > 55f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    offsetYAnimatable.animateTo(
                                        targetValue = 250f,
                                        animationSpec = tween(150, easing = FastOutSlowInEasing)
                                    )
                                    onDismiss()
                                    offsetYAnimatable.snapTo(0f)
                                    offsetXAnimatable.snapTo(0f)
                                }
                            } else {
                                val offsetX = offsetXAnimatable.value
                                val threshold = 80f
                                if (offsetX > threshold) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipPrevious()
                                } else if (offsetX < -threshold) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipNext()
                                }
                                scope.launch {
                                    offsetXAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                                    offsetYAnimatable.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                                }
                            }
                        }
                    )
                }
        ) {
            Surface(
                shape = miniShape,
                color = when {
                    appearance.miniPlayerStyle == MiniPlayerStyle.ML_EXPRESSIVE_COOKIE ->
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    isGlassMini ->
                        MaterialTheme.colorScheme.surface.copy(alpha = if (isLightMini) 0.76f else 0.62f)
                    else ->
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f)
                },
                tonalElevation = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN || appearance.baseDesignLanguage == BaseDesignLanguage.FLAT_MINIMAL) 0.dp else 6.dp,
                shadowElevation = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN || appearance.baseDesignLanguage == BaseDesignLanguage.FLAT_MINIMAL) 0.dp else 4.dp,
                border = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN) null else androidx.compose.foundation.BorderStroke(
                    width = if (isGlassMini) 0.75.dp else 1.dp,
                    brush = if (isGlassMini) {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isLightMini) 0.72f else 0.36f),
                                Color.White.copy(alpha = if (isLightMini) 0.18f else 0.08f),
                                Color.White.copy(alpha = if (isLightMini) 0.42f else 0.20f),
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                            )
                        )
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(miniHeight)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onExpandPlayer()
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isGlowEnabled) {
                                Modifier.drawWithCache {
                                    val w = size.width
                                    val h = size.height
                                    val leftGlow = Brush.radialGradient(
                                        colors = listOf(primaryColor.copy(alpha = 0.24f), Color.Transparent),
                                        center = Offset(w * 0.18f, h * 0.5f),
                                        radius = w * 0.55f
                                    )
                                    val rightGlow = Brush.radialGradient(
                                        colors = listOf(primaryColor.copy(alpha = 0.14f), Color.Transparent),
                                        center = Offset(w * 0.85f, h * 0.5f),
                                        radius = w * 0.45f
                                    )
                                    onDrawBehind {
                                        drawRect(leftGlow)
                                        drawRect(rightGlow)
                                    }
                                }
                            } else Modifier
                        )
                ) {
                    if (appearance.miniPlayerStyle == MiniPlayerStyle.EXPANDABLE_DRAWER) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 5.dp)
                                .width(34.dp)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f) },
                                color = primaryColor,
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f),
                                strokeWidth = if (appearance.miniPlayerStyle == MiniPlayerStyle.AT_CIRCULAR_WAVY) 3.5.dp else 2.5.dp,
                                modifier = Modifier.size(if (appearance.miniPlayerStyle == MiniPlayerStyle.AT_CIRCULAR_WAVY) 46.dp else 44.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
                                    .rotate(if (isPlaying && !appearance.reduceAnimation && appearance.miniPlayerStyle == MiniPlayerStyle.FLOATING_TURNTABLE) spinningRotation else 0f),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!currentSong.coverUrl.isNullOrBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(
                                            ImageRequest.Builder(LocalContext.current)
                                                .data(currentSong.coverUrl)
                                                .crossfade(true)
                                                .build()
                                        ),
                                        contentDescription = "MiniPlayer Artwork",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.MusicNote, null, tint = primaryColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentSong.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentSong.artistName,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (appearance.miniPlayerStyle != MiniPlayerStyle.EDGE_PEEK) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipPrevious()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                            }
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPlayPause()
                            },
                            modifier = Modifier.size(40.dp).scale(playPauseScale)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (appearance.miniPlayerStyle != MiniPlayerStyle.EDGE_PEEK) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipNext()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    if (appearance.miniPlayerStyle == MiniPlayerStyle.FULL_WIDTH_WAVEFORM) {
                        val safeProg = if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .padding(horizontal = 10.dp, vertical = 1.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            repeat(36) { idx ->
                                val frac = idx / 36f
                                val h = 2f + 6f * abs(sin(idx * 0.8 + if (isPlaying) safeProg * 12.0 else 0.0)).toFloat()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(h.dp)
                                        .clip(CircleShape)
                                        .background(if (frac <= safeProg) primaryColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
