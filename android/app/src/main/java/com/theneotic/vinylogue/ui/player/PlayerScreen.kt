package com.theneotic.vinylogue.ui.player

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import coil.compose.rememberAsyncImagePainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinylogue.core.audio.offload.AudioOutputResolver
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.data.remote.canvas.CanvasArtworkRepository
import com.theneotic.vinylogue.data.remote.lyrics.LyricsLine
import com.theneotic.vinylogue.service.VinyloguePlaybackService
import com.theneotic.vinylogue.ui.aod.AodPlayerScreen
import com.theneotic.vinylogue.ui.component.LoopingCanvasVideo
import com.theneotic.vinylogue.ui.component.VinylTurntable
import com.theneotic.vinylogue.ui.component.WavySliderExpressive
import com.theneotic.vinylogue.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    song: SongEntity?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    lyrics: List<LyricsLine>,
    queue: List<SongEntity> = emptyList(),
    isAutoMixEnabled: Boolean = false,
    onToggleAutoMix: () -> Unit = {},
    onSelectTrack: (SongEntity) -> Unit = {},
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadOffline: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (song == null) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    var showLyrics by remember { mutableStateOf(false) }
    var showDspRack by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAod by remember { mutableStateOf(false) }
    var showSleepTimerModal by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showVolumeBar by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var speedLabel by remember { mutableStateOf("45 RPM") }
    var isShuffleActive by remember {
        mutableStateOf(VinyloguePlaybackService.instance?.isShuffleEnabled() ?: false)
    }
    var repeatMode by remember {
        mutableIntStateOf(VinyloguePlaybackService.instance?.getRepeatMode() ?: 0)
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var currentVolume by remember {
        mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7)
    }
    val maxVolume = remember {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
    }

    val canvasRepo = remember { CanvasArtworkRepository() }
    var canvasVideoUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(song.songId) {
        coroutineScope.launch {
            val canvas = canvasRepo.resolveCanvas(song.title, song.artistName)
            canvasVideoUrl = canvas?.videoUrl
        }
    }

    if (showAod) {
        AodPlayerScreen(
            title = song.title,
            artist = song.artistName,
            isPlaying = isPlaying,
            onDismissAod = { showAod = false }
        )
        return
    }

    val progressFraction = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val formattedCurrentTime = remember(currentPositionMs) {
        val totalSec = currentPositionMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format("%02d:%02d", min, sec)
    }

    val formattedDuration = remember(durationMs) {
        val totalSec = durationMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format("%02d:%02d", min, sec)
    }

    val playPauseScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.08f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playScale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // Dynamic Ambient Artwork Blur Layer
        if (!song.coverUrl.isNullOrBlank()) {
            Image(
                painter = rememberAsyncImagePainter(song.coverUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(70.dp)
                    .alpha(0.24f)
            )
        }

        // Spotify Canvas Looping 8-Second Video Canvas
        if (!canvasVideoUrl.isNullOrBlank()) {
            LoopingCanvasVideo(
                videoUrl = canvasVideoUrl!!,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.35f)
            )
        }

        // Atmospheric radial aura
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        VinylGold.copy(alpha = 0.16f),
                        DarkSurface.copy(alpha = 0.5f),
                        PureBlack
                    ),
                    center = center,
                    radius = size.width * 0.9f
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Bar with Collapse, Turntable Heading, AOD Button, Queue Button, and Favorite
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = TextPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "VINYL AUDIO ENGINE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        color = VinylGold
                    )
                    Text(
                        text = song.albumTitle ?: "Audiophile Master",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // AOD Button
                    IconButton(
                        onClick = { showAod = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Always On Display",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Sleep Timer Button
                    val remainingSleepMs = remember(showSleepTimerModal) {
                        VinyloguePlaybackService.instance?.getSleepTimerRemainingMs() ?: 0L
                    }
                    IconButton(
                        onClick = { showSleepTimerModal = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Sleep Timer",
                            tint = if (remainingSleepMs > 0L) VinylGold else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Queue Button
                    IconButton(
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QueueMusic,
                            contentDescription = "Queue",
                            tint = if (showQueueSheet) VinylGold else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Favorite Button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (song.isLiked) CrimsonVelvet else TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // 2. Center: Spinning Vinyl Record Turntable or Synced Lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (showLyrics) {
                    LyricsSheet(
                        lyrics = lyrics,
                        currentPositionMs = currentPositionMs,
                        onSeekTo = onSeekTo,
                        songTitle = song?.title ?: "Vinylogue Audio",
                        artistName = song?.artistName ?: "Unknown Artist",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                    )
                } else {
                    VinylTurntable(
                        coverUrl = song.coverUrl,
                        isPlaying = isPlaying,
                        size = 280.dp
                    )
                }
            }

            // 3. Track Info (Title & Artist)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = song.title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = song.artistName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Expressive Wavy Seekbar
            Column(modifier = Modifier.fillMaxWidth()) {
                WavySliderExpressive(
                    value = progressFraction,
                    onValueChange = { frac ->
                        val targetMs = (frac * durationMs).toLong()
                        onSeekTo(targetMs)
                    },
                    isPlaying = isPlaying,
                    activeColor = VinylGold,
                    inactiveColor = BorderSubtle
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = formattedCurrentTime, fontSize = 12.sp, color = TextSecondary)
                    Text(text = formattedDuration, fontSize = 12.sp, color = TextSecondary)
                }
            }

            // In-Player Volume Bar Slider
            AnimatedVisibility(visible = showVolumeBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = currentVolume.toFloat(),
                        onValueChange = {
                            currentVolume = it.toInt()
                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, currentVolume, 0)
                        },
                        valueRange = 0f..maxVolume.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = VinylGold, activeTrackColor = VinylGold),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Playback Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Shuffle
                IconButton(onClick = {
                    val newState = !isShuffleActive
                    isShuffleActive = newState
                    VinyloguePlaybackService.instance?.setShuffleModeEnabled(newState)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffleActive) VinylGold else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Previous
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSkipPrevious()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(34.dp))
                }

                // Play / Pause Button with tactile spring
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .scale(playPauseScale)
                        .clip(CircleShape)
                        .background(VinylGold)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = PureBlack,
                        modifier = Modifier.size(38.dp)
                    )
                }

                // Next
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSkipNext()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(34.dp))
                }

                // Repeat Mode (0: Off, 1: Repeat All, 2: Repeat One)
                IconButton(onClick = {
                    repeatMode = (repeatMode + 1) % 3
                    VinyloguePlaybackService.instance?.setRepeatMode(repeatMode)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }) {
                    Icon(
                        imageVector = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatMode > 0) VinylGold else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 6. Utility Action Dock (Volume, Lyrics, DSP Rack, Speed/Pitch RPM, Download)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Volume Bar Toggle
                IconButton(onClick = { showVolumeBar = !showVolumeBar }) {
                    Icon(
                        imageVector = if (showVolumeBar) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown,
                        contentDescription = "Volume Bar",
                        tint = if (showVolumeBar) VinylGold else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Lyrics Toggle
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(
                        imageVector = Icons.Rounded.Article,
                        contentDescription = "Lyrics",
                        tint = if (showLyrics) VinylGold else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Hardware Equalizer / Studio DSP Rack Dialog
                IconButton(onClick = { showDspRack = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "DSP Equalizer",
                        tint = if (showDspRack) VinylGold else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Speed / RPM Pitch Selector
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DarkSurfaceCard)
                        .clickable { showSpeedMenu = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = speedLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (playbackSpeed != 1.0f) VinylGold else TextSecondary
                    )

                    DropdownMenu(
                        expanded = showSpeedMenu,
                        onDismissRequest = { showSpeedMenu = false },
                        modifier = Modifier.background(DarkSurfaceElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("33⅓ RPM (0.75x Vinyl)", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                playbackSpeed = 0.75f
                                speedLabel = "33⅓ RPM"
                                VinyloguePlaybackService.instance?.setPlaybackSpeedAndPitch(0.75f, 0.75f)
                                showSpeedMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("45 RPM (1.0x Normal)", color = VinylGold, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                            onClick = {
                                playbackSpeed = 1.0f
                                speedLabel = "45 RPM"
                                VinyloguePlaybackService.instance?.setPlaybackSpeedAndPitch(1.0f, 1.0f)
                                showSpeedMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("78 RPM (1.75x Vintage)", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                playbackSpeed = 1.75f
                                speedLabel = "78 RPM"
                                VinyloguePlaybackService.instance?.setPlaybackSpeedAndPitch(1.75f, 1.75f)
                                showSpeedMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Nightcore (1.25x)", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                playbackSpeed = 1.25f
                                speedLabel = "1.25x"
                                VinyloguePlaybackService.instance?.setPlaybackSpeedAndPitch(1.25f, 1.15f)
                                showSpeedMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Slowed + Reverb (0.85x)", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                playbackSpeed = 0.85f
                                speedLabel = "0.85x"
                                VinyloguePlaybackService.instance?.setPlaybackSpeedAndPitch(0.85f, 0.90f)
                                showSpeedMenu = false
                            }
                        )
                    }
                }

                // Download Offline
                IconButton(onClick = onDownloadOffline) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = "Download Offline",
                        tint = TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // DSP Rack Dialog (10-Band EQ + Audio Output Specs Inspector)
        if (showDspRack) {
            val service = VinyloguePlaybackService.instance
            DspRackDialog(
                equalizerManager = service?.getEqualizerManager(),
                audioOutputResolver = service?.audioOutputResolver ?: AudioOutputResolver(context),
                codec = "FLAC / Opus Hi-Res",
                bitrate = 320,
                onDismiss = { showDspRack = false }
            )
        }

        // Reorderable Queue Sheet with Auto-Mix Radio
        if (showQueueSheet) {
            QueueSheet(
                queue = queue,
                currentSong = song,
                isAutoMixEnabled = isAutoMixEnabled,
                onToggleAutoMix = onToggleAutoMix,
                onSelectTrack = { selectedSong ->
                    onSelectTrack(selectedSong)
                    showQueueSheet = false
                },
                onDismiss = { showQueueSheet = false }
            )
        }

        // Sleep Timer Selection Modal
        if (showSleepTimerModal) {
            val service = VinyloguePlaybackService.instance
            val remainingMs = service?.getSleepTimerRemainingMs() ?: 0L
            AlertDialog(
                onDismissRequest = { showSleepTimerModal = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = VinylGold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sleep Timer", fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (remainingMs > 0L) {
                            val minsLeft = (remainingMs / 60000).coerceAtLeast(1)
                            Text(
                                text = "Active timer: ~$minsLeft min remaining (with 30s gradual fade-out)",
                                fontSize = 12.sp,
                                color = VinylGold,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Text(
                                text = "Gradually fades out playback volume and pauses when timer ends.",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        listOf(15, 30, 45, 60).forEach { mins ->
                            Button(
                                onClick = {
                                    service?.setSleepTimer(mins)
                                    showSleepTimerModal = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight)
                            ) {
                                Text("$mins Minutes", color = TextPrimary)
                            }
                        }

                        if (remainingMs > 0L) {
                            OutlinedButton(
                                onClick = {
                                    service?.cancelSleepTimer()
                                    showSleepTimerModal = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonVelvet)
                            ) {
                                Text("Turn Off Timer")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSleepTimerModal = false }) {
                        Text("Close", color = VinylGold)
                    }
                },
                containerColor = DarkSurfaceElevated,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}
