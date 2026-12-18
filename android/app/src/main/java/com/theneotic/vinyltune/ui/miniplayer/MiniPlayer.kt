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
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MiniPlayer(
    currentSong: SongEntity?,
    isPlaying: Boolean,
    progressFraction: Float, // 0.0f to 1.0f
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
    val isGlowEnabled = appearance.miniPlayerGlowEnabled && appearance.miniPlayerStyle != MiniPlayerStyle.MINIMAL_CLEAN
    val miniHeight = if (appearance.miniPlayerStyle == MiniPlayerStyle.COMPACT_BAR) 56.dp else 64.dp
    val miniCorner = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN) 18.dp else 32.dp
    val primaryColor = MaterialTheme.colorScheme.primary

    val offsetXAnimatable = remember { Animatable(0f) }
    val offsetYAnimatable = remember { Animatable(0f) }
    var totalDragX by remember { mutableFloatStateOf(0f) }
    var totalDragY by remember { mutableFloatStateOf(0f) }

    // Vinyl spinning rotation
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

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Ambient Radial Glow Backdrop behind MiniPlayer Card
        if (isGlowEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val leftGlow = Brush.radialGradient(
                            colors = listOf(primaryColor.copy(alpha = 0.35f), primaryColor.copy(alpha = 0.10f), Color.Transparent),
                            center = Offset(w * 0.2f, h * 0.5f),
                            radius = w * 0.5f
                        )
                        val rightGlow = Brush.radialGradient(
                            colors = listOf(primaryColor.copy(alpha = 0.25f), Color.Transparent),
                            center = Offset(w * 0.8f, h * 0.5f),
                            radius = w * 0.5f
                        )
                        onDrawBehind {
                            drawRect(leftGlow)
                            drawRect(rightGlow)
                        }
                    }
            )
        }

        // Swipeable & Drag-to-Dismiss MiniPlayer Surface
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
                                // Dragging downwards to dismiss
                                scope.launch {
                                    offsetYAnimatable.snapTo((offsetYAnimatable.value + dragAmount.y).coerceAtLeast(0f))
                                }
                            } else if (appearance.swipeToSkipEnabled && abs(totalDragX) > abs(totalDragY)) {
                                // Dragging horizontally to skip
                                scope.launch {
                                    offsetXAnimatable.snapTo(offsetXAnimatable.value + dragAmount.x * 0.7f)
                                }
                            }
                        },
                        onDragEnd = {
                            if (offsetYAnimatable.value > 55f) {
                                // Dismiss miniplayer downwards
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
                                    offsetXAnimatable.animateTo(
                                        0f,
                                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                    )
                                    offsetYAnimatable.animateTo(
                                        0f,
                                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                    )
                                }
                            }
                        }
                    )
                }
        ) {
            Surface(
                shape = RoundedCornerShape(miniCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                tonalElevation = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN) 2.dp else 6.dp,
                shadowElevation = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN) 0.dp else 4.dp,
                border = if (appearance.miniPlayerStyle == MiniPlayerStyle.MINIMAL_CLEAN) null else androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(miniHeight)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onExpandPlayer()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Circular Vinyl Disc with Circular Progress Ring
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f) },
                            color = primaryColor,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(48.dp)
                        )

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
                                .rotate(if (isPlaying) spinningRotation else 0f),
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
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Title & Artist Name
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = currentSong.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = currentSong.artistName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Skip Previous Button (|<<)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSkipPrevious()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Play/Pause Circle Button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayPause()
                        },
                        modifier = Modifier
                            .size(42.dp)
                            .scale(playPauseScale)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(primaryColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Skip Next Button (>>|)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSkipNext()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
