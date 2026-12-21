package com.theneotic.vinyltune.ui.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.viewinterop.AndroidView
import coil3.SingletonImageLoader
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.theneotic.vinyltune.core.audio.offload.AudioOutputResolver
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.remote.canvas.CanvasArtworkRepository
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.domain.model.NerdStats
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import com.theneotic.vinyltune.ui.aod.AodPlayerScreen
import com.theneotic.vinyltune.ui.component.LoopingCanvasVideo
import com.theneotic.vinyltune.ui.component.MeshGradientBackground
import com.theneotic.vinyltune.ui.component.MetroSlider
import com.theneotic.vinyltune.ui.component.NerdStatsModal
import com.theneotic.vinyltune.ui.component.SquigglySlider
import com.theneotic.vinyltune.ui.component.ThinSlider
import com.theneotic.vinyltune.ui.component.VinylTurntable
import com.theneotic.vinyltune.ui.component.WavySliderExpressive
import com.theneotic.vinyltune.ui.component.rememberArtworkColors
import com.theneotic.vinyltune.ui.theme.*
import com.theneotic.vinyltune.vinyl.model.SurfaceStyle
import com.theneotic.vinyltune.vinyl.palette.AlbumVinylPalette
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager
import com.theneotic.vinyltune.vinyl.ui.CustomVinylTurntable
import com.theneotic.vinyltune.vinyl.ui.VinylCustomizationSheet
import com.theneotic.vinyltune.vinyl.ui.VinylModeToggleSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val experience by VinylModeManager.experience.collectAsState()
    val deckConfig by VinylModeManager.deck.collectAsState()
    val artworkRadius = if (appearance.customCornerRadiusDp > 0) appearance.customCornerRadiusDp.dp else appearance.artworkShape.radius
    val nerdStatsSnapshot by NerdStats.current.collectAsState()

    var showVinylStudio by remember { mutableStateOf(false) }
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var vinylPalette by remember { mutableStateOf(VinylPaletteColors()) }

    var showLyrics by remember { mutableStateOf(false) }
    var showDspRack by remember { mutableStateOf(false) }
    var showNerdStatsDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showAod by remember { mutableStateOf(false) }
    var showSleepTimerModal by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showLyricsOffset by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }
    val offsetHazeState = remember { dev.chrisbanes.haze.HazeState() }
    var showTurntableMode by remember(appearance.playerDesignStyle) {
        mutableStateOf(appearance.playerDesignStyle == PlayerDesignStyle.VINYL_TURNTABLE)
    }
    var isMoreMenuOpen by remember { mutableStateOf(false) }

    var isVideoMode by remember { mutableStateOf(false) }
    var resolvedVideoId by remember { mutableStateOf<String?>(null) }
    var isResolvingVideo by remember { mutableStateOf(false) }
    var videoErrorMessage by remember { mutableStateOf<String?>(null) }
    var videoStartSec by remember { mutableIntStateOf(0) }
    val onlineMusicRepo = remember(context) { OnlineMusicRepository(context) }
    val youtubeIdRegex = remember { Regex("^[A-Za-z0-9_-]{11}$") }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playbackPitch by remember { mutableFloatStateOf(1.0f) }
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
        isVideoMode = false
        resolvedVideoId = null
        isResolvingVideo = false
        videoErrorMessage = null
        videoStartSec = 0
        try {
            val canvas = canvasRepo.resolveCanvas(song.title, song.artistName)
            canvasVideoUrl = canvas?.videoUrl
        } catch (_: Exception) {}
    }

    LaunchedEffect(isVideoMode, song.songId) {
        if (!isVideoMode) {
            isResolvingVideo = false
            videoErrorMessage = null
            return@LaunchedEffect
        }
        videoStartSec = (currentPositionMs / 1000L).toInt().coerceAtLeast(0)
        isResolvingVideo = true
        videoErrorMessage = null
        resolvedVideoId = null

        val directId = song.songId.takeIf { youtubeIdRegex.matches(it) }
        val foundId = if (directId != null) {
            directId
        } else {
            runCatching {
                withContext(Dispatchers.IO) {
                    val query = "${song.title} ${song.artistName} official music video".trim()
                    onlineMusicRepo.searchOnline(query)
                        .firstOrNull { youtubeIdRegex.matches(it.songId) }
                        ?.songId
                }
            }.getOrNull()
        }

        if (foundId != null) {
            VinyltunePlaybackService.instance?.exoPlayer?.pause()
            resolvedVideoId = foundId
        } else {
            videoErrorMessage = "Official music video unavailable for this track."
        }
        isResolvingVideo = false
    }

    DisposableEffect(Unit) {
        onDispose {
            isVideoMode = false
            resolvedVideoId = null
        }
    }

    LaunchedEffect(song.coverUrl) {
        val url = song.coverUrl
        if (url.isNullOrBlank()) {
            coverBitmap = null
            vinylPalette = VinylPaletteColors()
            return@LaunchedEffect
        }
        val bmp = runCatching {
            val loader = SingletonImageLoader.get(context)
            val req = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
            loader.execute(req).image?.toBitmap()
        }.getOrNull()
        coverBitmap = bmp
        vinylPalette = AlbumVinylPalette.extract(bmp)
    }

    if (showAod) {
        androidx.activity.compose.BackHandler { showAod = false }
        AodPlayerScreen(
            title = song.title,
            artist = song.artistName,
            isPlaying = isPlaying,
            onDismissAod = { showAod = false }
        )
        return
    }

    if (showLyrics) {
        androidx.activity.compose.BackHandler { showLyrics = false }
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

    fun dispatchSwipeAction(action: SwipeAction) {
        when (action) {
            SwipeAction.NONE -> Unit
            SwipeAction.SKIP_NEXT -> onSkipNext()
            SwipeAction.SKIP_PREV -> onSkipPrevious()
            SwipeAction.LIKE -> onToggleFavorite()
            SwipeAction.LYRICS -> if (appearance.showLyricsButton) showLyrics = true
            SwipeAction.QUEUE -> if (appearance.showQueueButton) showQueueSheet = true
            SwipeAction.CLOSE -> {
                isVideoMode = false
                onDismiss()
            }
            SwipeAction.VOLUME_UP -> {
                val target = (currentVolume + 1).coerceIn(streamMinVolume, streamMaxVolume)
                currentVolume = target
                runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
            }
            SwipeAction.VOLUME_DOWN -> {
                val target = (currentVolume - 1).coerceIn(streamMinVolume, streamMaxVolume)
                currentVolume = target
                runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Dynamic Appearance Backdrop (All 8 selectable styles from §3.2)
        val rawMeshPalette = rememberArtworkColors(imageUrl = song.coverUrl)
        val meshPalette = remember(rawMeshPalette, appearance.meshSaturationBoost) {
            val boost = appearance.meshSaturationBoost.coerceIn(0.4f, 1.8f)
            com.theneotic.vinyltune.ui.component.MeshPalette(
                rawMeshPalette.colors.map { c ->
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(
                        android.graphics.Color.argb(
                            (c.alpha * 255).toInt(),
                            (c.red * 255).toInt(),
                            (c.green * 255).toInt(),
                            (c.blue * 255).toInt()
                        ), hsv
                    )
                    hsv[1] = (hsv[1] * boost).coerceIn(0f, 1f)
                    androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor((c.alpha * 255).toInt(), hsv))
                }
            )
        }
        when (appearance.backdropShaderStyle) {
            BackdropShaderStyle.PURE_BLACK_STATIC -> Unit
            BackdropShaderStyle.SOLID_DYNAMIC -> {
                val tint = meshPalette.colors.firstOrNull() ?: MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tint.copy(alpha = 0.28f))
                )
            }
            BackdropShaderStyle.MESH_ORBITING_4NODE -> {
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
                if (!song.coverUrl.isNullOrBlank() && !appearance.reduceDynamicBlur &&
                    appearance.baseDesignLanguage != BaseDesignLanguage.FLAT_MINIMAL
                ) {
                    val blurDp = (28f * appearance.blurStrength.coerceIn(0.2f, 1.4f)).dp
                    Image(
                        painter = rememberAsyncImagePainter(song.coverUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) Modifier.blur(blurDp) else Modifier)
                            .alpha(if (appearance.backdropShaderStyle == BackdropShaderStyle.CHROMATIC_WASH_15) 0.42f else 0.34f)
                    )
                }
            }
            BackdropShaderStyle.MOTION_CANVAS_BACKDROP -> {
                if (!canvasVideoUrl.isNullOrBlank() && appearance.animatedCanvasEnabled) {
                    LoopingCanvasVideo(
                        videoUrl = canvasVideoUrl!!,
                        modifier = Modifier.fillMaxSize().alpha(0.55f)
                    )
                } else {
                    MeshGradientBackground(
                        palette = meshPalette,
                        trackKey = song.songId,
                        driftMillis = appearance.meshAutoFreezeMs.toInt().coerceAtLeast(0),
                        continuous = false,
                        blurRadius = (56f * appearance.blurStrength.coerceIn(0.25f, 1.4f)).dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            BackdropShaderStyle.STATIC_USER_IMAGE -> {
                val imgUri = appearance.customBackdropImageUri ?: song.coverUrl
                if (!imgUri.isNullOrBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(imgUri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.45f)
                    )
                }
            }
            BackdropShaderStyle.GRADIENT_DUAL_STOP -> {
                val top = meshPalette.colors.firstOrNull() ?: MaterialTheme.colorScheme.primary
                val bottom = if (appearance.themeMode == ThemeMode.LIGHT) MaterialTheme.colorScheme.background else Color.Black
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(colors = listOf(top.copy(alpha = 0.55f), bottom)))
                )
            }
            BackdropShaderStyle.GLOW_ORBIT_6NODE -> {
                MeshGradientBackground(
                    palette = meshPalette,
                    trackKey = song.songId,
                    driftMillis = 20_000,
                    continuous = !appearance.reduceAnimation,
                    blurRadius = (72f * appearance.blurStrength.coerceIn(0.3f, 1.5f)).dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            BackdropShaderStyle.PARTICLE_AMBIENT -> {
                val accent = meshPalette.colors.firstOrNull() ?: MaterialTheme.colorScheme.primary
                val secondary = meshPalette.colors.getOrNull(1) ?: MaterialTheme.colorScheme.secondary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.32f), secondary.copy(alpha = 0.14f), Color.Black),
                                radius = 950f
                            )
                        )
                )
            }
        }

        // Animated Album Canvas overlay (independent toggle per §3.2)
        if (appearance.animatedCanvasEnabled &&
            !canvasVideoUrl.isNullOrBlank() &&
            appearance.backdropShaderStyle != BackdropShaderStyle.MOTION_CANVAS_BACKDROP &&
            appearance.backdropShaderStyle != BackdropShaderStyle.PURE_BLACK_STATIC
        ) {
            LoopingCanvasVideo(
                videoUrl = canvasVideoUrl!!,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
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
                .pointerInput(
                    appearance.swipeLeftAction,
                    appearance.swipeRightAction,
                    appearance.swipeUpAction,
                    appearance.swipeDownAction
                ) {
                    var dragX = 0f
                    var dragY = 0f
                    detectDragGestures(
                        onDragStart = { dragX = 0f; dragY = 0f },
                        onDragEnd = {
                            if (kotlin.math.abs(dragY) >= kotlin.math.abs(dragX)) {
                                if (dragY > 110f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dispatchSwipeAction(appearance.swipeDownAction)
                                } else if (dragY < -90f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dispatchSwipeAction(appearance.swipeUpAction)
                                }
                            } else if (appearance.swipeToSkipEnabled) {
                                if (dragX < -100f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dispatchSwipeAction(appearance.swipeLeftAction)
                                } else if (dragX > 100f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dispatchSwipeAction(appearance.swipeRightAction)
                                }
                            }
                            dragX = 0f; dragY = 0f
                        },
                        onDragCancel = { dragX = 0f; dragY = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragX += dragAmount.x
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
                IconButton(
                    onClick = {
                        isVideoMode = false
                        onDismiss()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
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

                VinylModeToggleSwitch(
                    onOpenStudio = { showVinylStudio = true },
                    compact = true,
                )
            }

            // Upper Center: Dual-Experience Stage (Video Mode vs Vinyl Deck vs Modern Now-Playing Stage)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isVideoMode) {
                    val videoShape = RoundedCornerShape(artworkRadius.coerceAtLeast(18.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(videoShape)
                            .background(Color.Black)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), videoShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isResolvingVideo -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "Loading music video...",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                            }
                            resolvedVideoId != null -> {
                                EmbeddedYouTubeVideoPlayer(
                                    videoId = resolvedVideoId!!,
                                    startSec = videoStartSec,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VideocamOff,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = videoErrorMessage ?: "Video unavailable for this track.",
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }

                        // Compact pill toggle to switch right back to audio mode
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.72f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable { isVideoMode = false }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = "Switch to audio",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "AUDIO",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = Color.White
                            )
                        }
                    }
                } else {
                AnimatedContent(
                    targetState = experience.playerStyle,
                    label = "playerStyleTransition",
                ) { style ->
                    if (style == SurfaceStyle.VINYL) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CustomVinylTurntable(
                                config = deckConfig,
                                palette = vinylPalette,
                                isPlaying = isPlaying,
                                progress = if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f),
                                title = song.title,
                                artist = song.artistName,
                                artworkBitmap = coverBitmap,
                                playCount = song.playCount,
                                graphicsTier = experience.graphicsTier,
                                onTogglePlay = onPlayPause,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val activeStage = if (showTurntableMode) PlayerDesignStyle.VINYL_TURNTABLE else appearance.playerDesignStyle
                            when (activeStage) {
                    PlayerDesignStyle.VINYL_TURNTABLE -> VinylTurntable(
                        coverUrl = song.coverUrl,
                        isPlaying = isPlaying,
                        size = 280.dp
                    )
                    PlayerDesignStyle.LYRICS_FOCUS -> {
                        val activeIdx = lyrics.indexOfLast { it.startTimeMs <= currentPositionMs }
                        val prevLine = if (activeIdx > 0) lyrics.getOrNull(activeIdx - 1)?.text else null
                        val activeLine = lyrics.getOrNull(activeIdx)?.text
                            ?: "Tap Lyrics for full synchronized view"
                        val nextLine = if (activeIdx >= 0) lyrics.getOrNull(activeIdx + 1)?.text else null
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLyrics = true }
                                .padding(horizontal = 16.dp)
                        ) {
                            if (!prevLine.isNullOrBlank()) {
                                Text(
                                    text = prevLine,
                                    fontSize = (15f * appearance.lyricsFontScale).sp,
                                    color = Color.White.copy(alpha = 0.36f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            Text(
                                text = activeLine,
                                fontSize = (24f * appearance.lyricsFontScale).sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                lineHeight = (32f * appearance.lyricsFontScale).sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!nextLine.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = nextLine,
                                    fontSize = (15f * appearance.lyricsFontScale).sp,
                                    color = Color.White.copy(alpha = 0.42f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Tap for full word-synced lyrics",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        }
                    }
                    PlayerDesignStyle.QUEUE_FIRST -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(artworkRadius))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(artworkRadius))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("UP NEXT", fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "${queue.size} track${if (queue.size == 1) "" else "s"} in queue",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                            queue.take(5).forEach { qSong ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectTrack(qSong) }
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = qSong.title,
                                        fontSize = 13.sp,
                                        color = if (qSong.songId == song.songId) MaterialTheme.colorScheme.primary else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = qSong.artistName,
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                            if (queue.isEmpty()) {
                                Text("Queue is empty", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
                            }
                        }
                    }
                    PlayerDesignStyle.AUDIOPHILE_SIGNAL -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(164.dp)
                                    .clip(RoundedCornerShape(artworkRadius))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(artworkRadius)),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                    .clickable { showNerdStatsDialog = true }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("SIGNAL CHAIN", fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "${NerdStats.codecLabel(nerdStatsSnapshot?.mimeType)?.uppercase() ?: "OPUS"} · ${nerdStatsSnapshot?.sampleRateHz?.div(1000.0) ?: 48.0} kHz · ${nerdStatsSnapshot?.bitDepth ?: 16}-bit",
                                    fontSize = 13.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (nerdStatsSnapshot?.isLossless == true) "Bit-exact lossless path active" else "Float DSP chain · Tap for full Nerd Stats",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }
                    PlayerDesignStyle.MINIMALIST_TEXT -> {
                        Column(
                            horizontalAlignment = Alignment.Start,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = song.albumTitle ?: "SINGLE",
                                fontSize = 11.sp,
                                letterSpacing = 2.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = song.title,
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = song.artistName,
                                fontSize = 18.sp,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                    PlayerDesignStyle.WAVEFORM_STAGE -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(180.dp)
                                    .clip(RoundedCornerShape(artworkRadius))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!song.coverUrl.isNullOrBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(song.coverUrl),
                                        contentDescription = song.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val bars = 28
                                val safeP = if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f)
                                repeat(bars) { idx ->
                                    val barPos = idx.toFloat() / bars
                                    val h = 10f + 38f * kotlin.math.abs(kotlin.math.sin((idx * 0.65) + if (isPlaying) safeP * 14.0 else 0.0)).toFloat()
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(h.dp)
                                            .clip(CircleShape)
                                            .background(if (barPos <= safeP) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f))
                                    )
                                }
                            }
                        }
                    }
                    PlayerDesignStyle.COMPACT_MINI_CARD -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                                .padding(18.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(artworkRadius))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                                }
                            }
                            Text(
                                text = song.albumTitle ?: "Studio Single",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    PlayerDesignStyle.LANDSCAPE_SPLIT -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(148.dp)
                                    .clip(RoundedCornerShape(artworkRadius))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = song.albumTitle ?: "NOW PLAYING",
                                    fontSize = 10.sp,
                                    letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.title,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artistName,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val snippet = lyrics.lastOrNull { it.startTimeMs <= currentPositionMs }?.text
                                if (!snippet.isNullOrBlank()) {
                                    Text(
                                        text = "“$snippet”",
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.55f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    PlayerDesignStyle.AT_V11_EDITORIAL -> {
                        val editorialShape = com.theneotic.vinyltune.ui.component.ContinuousCornerShape(10)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(0.92f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(editorialShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), editorialShape),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LYRICS",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.clickable { showLyrics = true }
                                )
                                Text("•", fontSize = 10.sp, color = Color.White.copy(alpha = 0.35f))
                                Text(
                                    text = "QUEUE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.clickable { showQueueSheet = true }
                                )
                                Text("•", fontSize = 10.sp, color = Color.White.copy(alpha = 0.35f))
                                Text(
                                    text = "INFO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { showNerdStatsDialog = true }
                                )
                            }
                        }
                    }
                    PlayerDesignStyle.AT_V9_MORPH_DECK -> {
                        val morphScale by animateFloatAsState(
                            targetValue = if (isPlaying) 1.0f else 0.93f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "morphDeckScale"
                        )
                        val morphShape = RoundedCornerShape(if (isPlaying) 36.dp else 22.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .aspectRatio(1f)
                                .scale(morphScale)
                                .clip(morphShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f), morphShape)
                                .clickable { onPlayPause() },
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
                                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(if (isPlaying) 14.dp else 24.dp))
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(if (isPlaying) 14.dp else 24.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    PlayerDesignStyle.BC_DEFAULT_MESH -> {
                        val glassShape = com.theneotic.vinyltune.ui.component.ContinuousCornerShape(10)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.96f)
                                .aspectRatio(1f)
                                .clip(glassShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.2.dp, Color.White.copy(alpha = 0.26f), glassShape)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(glassShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Black.copy(alpha = 0.22f))
                                            )
                                        )
                                )
                            }
                        }
                    }
                    PlayerDesignStyle.ML_MODERN_EXPRESSIVE -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .clip(RoundedCornerShape(32.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(32.dp))
                                .padding(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
                                }
                            }
                            Text(
                                text = (song.albumTitle ?: "EXPRESSIVE MASTER").uppercase(),
                                fontSize = 10.sp,
                                letterSpacing = 1.6.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    PlayerDesignStyle.MOTION_CANVAS -> {
                        val canvasShape = RoundedCornerShape(artworkRadius.coerceAtLeast(18.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.94f)
                                .fillMaxHeight(0.94f)
                                .clip(canvasShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f), canvasShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!canvasVideoUrl.isNullOrBlank() && appearance.animatedCanvasEnabled) {
                                LoopingCanvasVideo(videoUrl = canvasVideoUrl!!, modifier = Modifier.fillMaxSize())
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(12.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("LIVE CANVAS", fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            } else if (!song.coverUrl.isNullOrBlank()) {
                                Image(
                                    painter = rememberAsyncImagePainter(song.coverUrl),
                                    contentDescription = song.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
                            }
                        }
                    }
                    PlayerDesignStyle.APPLE_SLEEVE -> {
                        val sleeveShape = RoundedCornerShape(artworkRadius.coerceAtLeast(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.94f)
                                .clip(sleeveShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                        )
                                    )
                            )
                        }
                    }
                    PlayerDesignStyle.CLASSIC_COVER -> {
                        val coverMod = if (appearance.fullBleedArtwork) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(276.dp)
                        val stageShape = RoundedCornerShape(artworkRadius)
                        Box(
                            modifier = coverMod
                                .clip(stageShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), stageShape),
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
                        }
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
                                text = {
                                    Text(
                                        if (isVideoMode) "Switch to audio" else "Convert to video",
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isVideoMode) Icons.Rounded.MusicNote else Icons.Rounded.OndemandVideo,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    isMoreMenuOpen = false
                                    isVideoMode = !isVideoMode
                                }
                            )
                            if (appearance.aodEnabled) {
                                DropdownMenuItem(
                                    text = { Text("AOD Ambient Display", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        isMoreMenuOpen = false
                                        showAod = true
                                    }
                                )
                            }
                            if (appearance.enableEqualizer) {
                                DropdownMenuItem(
                                    text = { Text("Equalizer & DSP Rack", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        isMoreMenuOpen = false
                                        showDspRack = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Playback Speed / RPM", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showSpeedMenu = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Lyrics Timing Offset", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showLyricsOffset = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Track Tags", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    isMoreMenuOpen = false
                                    showTagEditor = true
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

            Spacer(modifier = Modifier.height(10.dp))

            // Live inline current-lyric line above progress bar
            if (appearance.showLyricsButton &&
                appearance.playerDesignStyle != PlayerDesignStyle.LYRICS_FOCUS &&
                lyrics.isNotEmpty()
            ) {
                val inlineLine = lyrics.lastOrNull { it.startTimeMs <= currentPositionMs }?.text
                if (!inlineLine.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showLyrics = true }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = inlineLine,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open lyrics",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Seek Bar & Time Indicators with Central Format Pill (Studio-configurable)
            Column(modifier = Modifier.fillMaxWidth()) {
                val safeFrac = if (progressFraction.isNaN()) 0f else progressFraction.coerceIn(0f, 1f)
                val seekToFrac: (Float) -> Unit = { frac ->
                    val targetMs = (frac.coerceIn(0f, 1f) * durationMs.coerceAtLeast(0L)).toLong()
                    onSeekTo(targetMs)
                }
                when (appearance.scrubberStyle) {
                    ScrubberStyle.WAVY_TURNTABLE -> WavySliderExpressive(
                        value = safeFrac,
                        onValueChange = seekToFrac,
                        isPlaying = isPlaying,
                        activeColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrubberStyle.SQUIGGLY_WAVE -> SquigglySlider(
                        value = safeFrac,
                        onValueChange = seekToFrac,
                        color = MaterialTheme.colorScheme.primary,
                        isPlaying = isPlaying,
                        animate = !appearance.reduceAnimation,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrubberStyle.METRO_RAIL -> MetroSlider(
                        value = safeFrac,
                        onValueChange = seekToFrac,
                        color = MaterialTheme.colorScheme.primary,
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrubberStyle.MINIMAL_FLAT -> ThinSlider(
                        value = safeFrac,
                        onValueChange = seekToFrac,
                        mixing = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ScrubberStyle.HAIRLINE_SPRING_THIN,
                    ScrubberStyle.GLOWING_WAVEFORM -> ThinSlider(
                        value = safeFrac,
                        onValueChange = seekToFrac,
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
                                if (appearance.showRpmIndicator && showTurntableMode) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "• $speedLabel",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    } else if (appearance.showRpmIndicator && showTurntableMode) {
                        Text(
                            text = speedLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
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

                // Output / Cast Selector Pill — respects showCastButton + cast protocol flags + transportSlots
                val anyCastEnabled = appearance.enableGoogleCast || appearance.enableFCast || appearance.enableDlna
                if (appearance.showCastButton || appearance.transportSlots.contains(TransportSlot.CAST) || anyCastEnabled) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable {
                            if (anyCastEnabled && appearance.showCastButton) showCastDialog = true
                            else showDspRack = true
                        }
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
                            text = if (anyCastEnabled && appearance.showCastButton) "Cast / Out" else "Speaker",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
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
        if (showCastDialog) {
        com.theneotic.vinyltune.ui.component.CastDialog(
            onDismiss = { showCastDialog = false },
            onDeviceSelected = { device ->
                android.widget.Toast.makeText(
                    context,
                    "Selected ${device.name} (${device.protocol.label})",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                showCastDialog = false
            }
        )
    }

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

        if (showLyricsOffset) {
            LyricsOffsetSheet(
                hazeState = offsetHazeState,
                onDismiss = { showLyricsOffset = false }
            )
        }

        if (showSpeedMenu) {
            AlertDialog(
                onDismissRequest = { showSpeedMenu = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Speed & Pitch", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Speed: ${"%.2f".format(playbackSpeed)}x ($speedLabel)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Slider(
                            value = playbackSpeed,
                            onValueChange = { newSpeed ->
                                playbackSpeed = newSpeed
                                speedLabel = when {
                                    kotlin.math.abs(newSpeed - 0.74f) < 0.05f -> "33 RPM"
                                    kotlin.math.abs(newSpeed - 1.0f) < 0.03f -> "45 RPM"
                                    kotlin.math.abs(newSpeed - 1.73f) < 0.06f -> "78 RPM"
                                    else -> "${"%.2f".format(newSpeed)}x"
                                }
                                VinyltunePlaybackService.instance?.setPlaybackSpeedAndPitch(playbackSpeed, playbackPitch)
                            },
                            valueRange = 0.5f..2.0f,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(0.75f to "33", 1.0f to "45", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (preset, label) ->
                                OutlinedButton(
                                    onClick = {
                                        playbackSpeed = preset
                                        speedLabel = when (preset) {
                                            0.75f -> "33 RPM"
                                            1.0f -> "45 RPM"
                                            else -> label
                                        }
                                        VinyltunePlaybackService.instance?.setPlaybackSpeedAndPitch(playbackSpeed, playbackPitch)
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                ) {
                                    Text(label, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pitch (independent): ${"%.2f".format(playbackPitch)}x",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Slider(
                            value = playbackPitch,
                            onValueChange = { newPitch ->
                                playbackPitch = newPitch
                                VinyltunePlaybackService.instance?.setPlaybackSpeedAndPitch(playbackSpeed, playbackPitch)
                            },
                            valueRange = 0.5f..2.0f,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSpeedMenu = false }) {
                        Text("Done", color = MaterialTheme.colorScheme.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        playbackSpeed = 1.0f
                        playbackPitch = 1.0f
                        speedLabel = "45 RPM"
                        VinyltunePlaybackService.instance?.setPlaybackSpeedAndPitch(1.0f, 1.0f)
                    }) {
                        Text("Reset")
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
            )
        }

        if (showVinylStudio) {
            VinylCustomizationSheet(
                palette = vinylPalette,
                title = song.title,
                artist = song.artistName,
                artworkBitmap = coverBitmap,
                onDismiss = { showVinylStudio = false },
            )
        }

        if (showTagEditor) {
            com.theneotic.vinyltune.ui.component.TagEditorSheet(
                song = song,
                onDismiss = { showTagEditor = false },
                onSaveSongTags = { updated ->
                    showTagEditor = false
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
                                .songDao().upsertSong(updated)
                        }
                    }
                }
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbeddedYouTubeVideoPlayer(
    videoId: String,
    startSec: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val embedUrl = remember(videoId, startSec) {
        "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&start=$startSec&playsinline=1&rel=0"
    }
    val webView = remember(context, videoId) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
        }
    }

    LaunchedEffect(webView, embedUrl) {
        webView.loadUrl(embedUrl)
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.clearHistory()
                webView.removeAllViews()
                webView.destroy()
            }
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}
