package com.theneotic.vinyltune.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.theneotic.vinyltune.core.audio.offload.AudioOutputResolver
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.remote.canvas.CanvasArtworkRepository
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.domain.model.NerdStats
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import com.theneotic.vinyltune.ui.aod.AodPlayerScreen
import com.theneotic.vinyltune.ui.component.LoopingCanvasVideo
import com.theneotic.vinyltune.ui.component.MeshGradientBackground
import com.theneotic.vinyltune.ui.component.NerdStatsModal
import com.theneotic.vinyltune.ui.component.ThinSlider
import com.theneotic.vinyltune.ui.component.VinylTurntable
import com.theneotic.vinyltune.ui.component.WavySliderExpressive
import com.theneotic.vinyltune.ui.component.rememberArtworkColors
import com.theneotic.vinyltune.ui.theme.*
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
    onLyricsUpdated: (List<LyricsLine>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (song == null) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val appearance = LocalAppearance.current
    val artworkRadius = if (appearance.customCornerRadiusDp > 0) appearance.customCornerRadiusDp.dp else appearance.artworkShape.radius
    val nerdStatsSnapshot by NerdStats.current.collectAsState()

    var showLyrics by remember { mutableStateOf(false) }
    var showDspRack by remember { mutableStateOf(false) }
    var showNerdStatsDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAod by remember { mutableStateOf(false) }
    var showSleepTimerModal by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showTurntableMode by remember(appearance.playerDesignStyle) {
        mutableStateOf(appearance.playerDesignStyle == PlayerDesignStyle.VINYL_TURNTABLE)
    }
    var isMoreMenuOpen by remember { mutableStateOf(false) }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var speedLabel by remember { mutableStateOf("45 RPM") }
    var isShuffleActive by remember {
        mutableStateOf(VinyltunePlaybackService.instance?.isShuffleEnabled() ?: false)
    }
    var repeatMode by remember {
        mutableIntStateOf(VinyltunePlaybackService.instance?.getRepeatMode() ?: 0)
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val streamMinVolume = remember {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                audioManager?.getStreamMinVolume(AudioManager.STREAM_MUSIC) ?: 0
            } else 0
        } catch (_: Exception) { 0 }
    }
    val streamMaxVolume = remember {
        try {
            (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(streamMinVolume + 1)
        } catch (_: Exception) { 15 }
    }
    var currentVolume by remember {
        val initialVol = try {
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
        } catch (_: Exception) { 7 }
        mutableIntStateOf(initialVol.coerceIn(streamMinVolume, streamMaxVolume))
    }

    val canvasRepo = remember { CanvasArtworkRepository() }
    var canvasVideoUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(song.songId) {
        try {
            val canvas = canvasRepo.resolveCanvas(song.title, song.artistName)
            canvasVideoUrl = canvas?.videoUrl
        } catch (_: Exception) {}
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

    if (showLyrics) {
        LyricsSheet(
            lyrics = lyrics,
            currentPositionMs = currentPositionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            onSeekTo = onSeekTo,
            onPlayPause = onPlayPause,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            songTitle = song.title,
            artistName = song.artistName,
            coverUrl = song.coverUrl,
            onDismiss = { showLyrics = false },
            onLyricsUpdated = onLyricsUpdated
        )
        return
    }

    val progressFraction = if (durationMs > 0 && !durationMs.toFloat().isNaN() && !currentPositionMs.toFloat().isNaN()) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val formattedCurrentTime = remember(currentPositionMs) {
        val totalSec = (currentPositionMs / 1000).coerceAtLeast(0L)
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format("%d:%02d", min, sec)
    }

    val formattedDuration = remember(durationMs) {
        val totalSec = (durationMs / 1000).coerceAtLeast(0L)
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format("%d:%02d", min, sec)
    }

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
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Dynamic Appearance Backdrop (Mesh / Cover Blur / Wash / OLED Black)
        when (appearance.backdropShaderStyle) {
            BackdropShaderStyle.PURE_BLACK_STATIC -> Unit
            BackdropShaderStyle.MESH_ORBITING_4NODE -> {
                val meshPalette = rememberArtworkColors(imageUrl = song.coverUrl)
                MeshGradientBackground(
                    palette = meshPalette,
                    trackKey = song.songId,
                    driftMillis = appearance.meshAutoFreezeMs.toInt().coerceAtLeast(0),
                    continuous = false,
                    blurRadius = (64f * appearance.blurStrength.coerceIn(0.25f, 1.4f)).dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            BackdropShaderStyle.CHROMATIC_WASH_15, BackdropShaderStyle.BLURRED_COVER_GLASS -> {
                if (!song.coverUrl.isNullOrBlank() && !appearance.reduceDynamicBlur) {
                    val blurDp = (28f * appearance.blurStrength.coerceIn(0.2f, 1.4f)).dp
                    Image(
                        painter = rememberAsyncImagePainter(song.coverUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) Modifier.blur(blurDp) else Modifier)
                            .alpha(0.35f)
                    )
                }
            }
        }

        // Spotify Canvas Looping Video
        if (!canvasVideoUrl.isNullOrBlank()) {
            LoopingCanvasVideo(
                videoUrl = canvasVideoUrl!!,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.35f)
            )
        }

        // Dark Studio Vignette Gradient Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.65f),
                            Color.Black.copy(alpha = 0.95f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    var dragY = 0f
                    detectDragGestures(
                        onDragStart = { dragY = 0f },
                        onDragEnd = {
                            if (dragY > 110f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDismiss()
                            } else if (dragY < -90f) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showQueueSheet = true
                            }
                            dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragY += dragAmount.y
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Collapse Chevron, "Now Playing", Subtitle, Turntable Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Now Playing",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = song.albumTitle ?: "Studio Master",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showTurntableMode = !showTurntableMode },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (showTurntableMode) Icons.Rounded.Album else Icons.Rounded.GraphicEq,
                        contentDescription = "Toggle Turntable",
                        tint = if (showTurntableMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Upper Center: Album Artwork Card / Vinyl Turntable / Lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (showTurntableMode) {
                    VinylTurntable(
                        coverUrl = song.coverUrl,
                        isPlaying = isPlaying,
                        size = 280.dp
                    )
                } else {
                    val coverMod = if (appearance.fullBleedArtwork) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    } else {
                        Modifier.size(285.dp)
                    }
                    Box(
                        modifier = coverMod
                            .clip(RoundedCornerShape(artworkRadius))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(artworkRadius)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!song.coverUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(song.coverUrl),
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(80.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Metadata Row: Title & Artist on left, 3-dots Menu & Like on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.artistName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 3-dots options menu
                    Box {
                        IconButton(
                            onClick = { isMoreMenuOpen = true },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "More",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = isMoreMenuOpen,
                            onDismissRequest = { isMoreMenuOpen = false },
                            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("AOD Ambient Display", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showAod = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Equalizer & DSP Rack", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showDspRack = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Playback Speed / RPM", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showSpeedMenu = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Download Offline", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    onDownloadOffline()
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Like Heart Button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite()
                        },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = if (song.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (song.isLiked) CrimsonVelvet else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Seek Bar & Time Indicators with Central Format Pill (Studio-configurable)
            Column(modifier = Modifier.fillMaxWidth()) {
                val safeFrac = if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f)
                if (appearance.scrubberStyle == ScrubberStyle.WAVY_TURNTABLE && appearance.wavySeekbarEnabled) {
                    WavySliderExpressive(
                        value = safeFrac,
                        onValueChange = { frac ->
                            val targetMs = (frac.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()
                            onSeekTo(targetMs)
                        },
                        isPlaying = isPlaying,
                        activeColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ThinSlider(
                        value = safeFrac,
                        onValueChange = { frac ->
                            val targetMs = (frac.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()
                            onSeekTo(targetMs)
                        },
                        mixing = isAutoMixEnabled && appearance.scrubberBeatPulse,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = formattedCurrentTime, fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))

                    if (appearance.showNerdStatsBadge) {
                        val badgeLabel = when {
                            nerdStatsSnapshot?.isHiRes == true -> "HI-RES LOSSLESS"
                            nerdStatsSnapshot?.isLossless == true -> "LOSSLESS"
                            else -> NerdStats.codecLabel(nerdStatsSnapshot?.mimeType)?.uppercase() ?: "OPUS"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.15f))
                                .clickable { showNerdStatsDialog = true }
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (nerdStatsSnapshot?.isLossless == true) Color(0xFF3DDC84) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = badgeLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Text(text = formattedDuration, fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Playback Transport (Shuffle, Prev, Big Play/Pause, Next, Repeat)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val newState = !isShuffleActive
                    isShuffleActive = newState
                    VinyltunePlaybackService.instance?.setShuffleModeEnabled(newState)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffleActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Previous
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSkipPrevious()
                    },
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        Icons.Rounded.FastRewind,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                // Play / Pause Button
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .scale(playPauseScale)
                        .clip(CircleShape)
                        .background(Color.White)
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
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        Icons.Rounded.FastForward,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }

                // Repeat Mode
                IconButton(onClick = {
                    repeatMode = (repeatMode + 1) % 3
                    VinyltunePlaybackService.instance?.setRepeatMode(repeatMode)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }) {
                    Icon(
                        imageVector = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatMode > 0) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Volume Slider Row
            if (appearance.showVolumeBar) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.VolumeMute,
                        contentDescription = "Mute",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = currentVolume.coerceIn(streamMinVolume, streamMaxVolume).toFloat(),
                        onValueChange = {
                            val target = it.toInt().coerceIn(streamMinVolume, streamMaxVolume)
                            currentVolume = target
                            try {
                                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            } catch (_: Exception) {}
                        },
                        valueRange = streamMinVolume.toFloat()..streamMaxVolume.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.VolumeUp,
                        contentDescription = "Volume Up",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Format Spec Subtitle
                Text(
                    text = listOfNotNull(
                        NerdStats.codecLabel(nerdStatsSnapshot?.mimeType) ?: "OPUS",
                        nerdStatsSnapshot?.bitrateKbps?.let { "$it kbps" },
                        nerdStatsSnapshot?.sampleRateHz?.let { "%.1f kHz".format(it / 1000.0) },
                        "Audiophile 32-bit Float"
                    ).joinToString(" • "),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Utility Dock: Queue, Lyrics, Sleep Timer, Audio Output Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Queue Button
                if (appearance.showQueueButton) {
                IconButton(
                    onClick = { showQueueSheet = true },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (showQueueSheet) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        Icons.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = if (showQueueSheet) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                }

                // Lyrics Button
                if (appearance.showLyricsButton) {
                IconButton(
                    onClick = { showLyrics = !showLyrics },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (showLyrics) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "Lyrics",
                        tint = if (showLyrics) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                }

                // Sleep Timer Button
                val remainingSleepMs = remember(showSleepTimerModal) {
                    VinyltunePlaybackService.instance?.getSleepTimerRemainingMs() ?: 0L
                }
                IconButton(
                    onClick = { showSleepTimerModal = true },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (remainingSleepMs > 0L) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = if (remainingSleepMs > 0L) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Output Selector Pill: [ Speaker ]
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable { showDspRack = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Speaker,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Speaker",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Stats for Nerds Telemetry Modal
        if (showNerdStatsDialog) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { showNerdStatsDialog = false }) {
                NerdStatsModal(
                    stats = nerdStatsSnapshot ?: NerdStats.Snapshot(
                        mimeType = "audio/opus",
                        bitrateKbps = 160,
                        sampleRateHz = 48_000,
                        channels = 2,
                    ),
                    onDismiss = { showNerdStatsDialog = false },
                )
            }
        }

        // DSP Rack Dialog (10-Band EQ + Audio Output Specs Inspector)
        if (showDspRack) {
            val service = VinyltunePlaybackService.instance
            DspRackDialog(
                equalizerManager = service?.getEqualizerManager(),
                audioOutputResolver = service?.audioOutputResolver ?: AudioOutputResolver(context),
                codec = "Opus 160 kbps Hi-Res",
                bitrate = 160,
                onDismiss = { showDspRack = false }
            )
        }

        // Reorderable Queue Sheet with Auto-Mix Radio
        if (showQueueSheet) {
            QueueSheet(
                queue = queue,
                currentSong = song,
                isPlaying = isPlaying,
                isAutoMixEnabled = isAutoMixEnabled,
                onToggleAutoMix = onToggleAutoMix,
                onSelectTrack = { selectedSong ->
                    onSelectTrack(selectedSong)
                    showQueueSheet = false
                },
                onClearQueue = {
                    val s = VinyltunePlaybackService.instance
                    s?.exoPlayer?.stop()
                    s?.exoPlayer?.clearMediaItems()
                },
                onToggleFavorite = onToggleFavorite,
                onDismiss = { showQueueSheet = false }
            )
        }

        // Sleep Timer Selection Modal
        if (showSleepTimerModal) {
            val service = VinyltunePlaybackService.instance
            val remainingMs = service?.getSleepTimerRemainingMs() ?: 0L
            AlertDialog(
                onDismissRequest = { showSleepTimerModal = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sleep Timer", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (remainingMs > 0L) {
                            val minsLeft = (remainingMs / 60000).coerceAtLeast(1)
                            Text(
                                text = "Active timer: ~$minsLeft min remaining (with 30s gradual fade-out)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Text(
                                text = "Gradually fades out playback volume and pauses when timer ends.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Text("$mins Minutes", color = MaterialTheme.colorScheme.onSurface)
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
                        Text("Close", color = MaterialTheme.colorScheme.primary)
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}
