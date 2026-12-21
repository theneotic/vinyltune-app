package com.theneotic.vinyltune.ui.player

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.data.remote.lyrics.LyricsSearchResult
import com.theneotic.vinyltune.data.remote.lyrics.SyncedLyricsManager
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    lyrics: List<LyricsLine>,
    currentPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    songTitle: String,
    artistName: String,
    coverUrl: String?,
    onDismiss: () -> Unit,
    onLyricsUpdated: (List<LyricsLine>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current
    val primaryColor = MaterialTheme.colorScheme.primary

    val lyricsManager = remember { SyncedLyricsManager(context) }
    val listState = rememberLazyListState()

    var showSearchSheet by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var showShareModal by remember { mutableStateOf(false) }
    var showTypographyControls by remember { mutableStateOf(false) }
    var customFontSizeSp by remember { mutableFloatStateOf(23f) }
    var lineSpacingMultiplier by remember(appearance.lyricsLineSpacingDp) {
        mutableFloatStateOf((appearance.lyricsLineSpacingDp / 10f).coerceIn(1.0f, 2.2f))
    }

    val lyricsOffsetMs by com.theneotic.vinyltune.data.settings.AppSettings.lyricsOffsetMs.collectAsState()
    val effectiveLyricsPosMs = (currentPositionMs + lyricsOffsetMs).coerceAtLeast(0L)
    val displayLyrics = remember(lyrics) {
        lyrics.filterNot { it.text.isBlank() || lyricsManager.looksLikeHtml(it.text) }
    }
    val activeIndex = remember(effectiveLyricsPosMs, displayLyrics) {
        val idx = displayLyrics.indexOfLast { it.startTimeMs <= effectiveLyricsPosMs }
        if (idx >= 0) idx else 0
    }

    LaunchedEffect(activeIndex, displayLyrics.size) {
        if (displayLyrics.isNotEmpty() && activeIndex in displayLyrics.indices) {
            listState.animateScrollToItem(
                index = (activeIndex - 2).coerceAtLeast(0)
            )
        }
    }

    val progressFraction = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val formattedCurrentTime = remember(currentPositionMs) {
        val totalSec = currentPositionMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        String.format("%d:%02d", min, sec)
    }

    val formattedDuration = remember(durationMs) {
        val totalSec = durationMs / 1000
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
            .background(
                if (appearance.themeMode == ThemeMode.LIGHT) Color(0xFFF9FAFB)
                else if (appearance.themeMode == ThemeMode.OLED_BLACK) PureBlack
                else Color(0xFF0A0A0E)
            )
    ) {
        // Ambient Album Blur Glow Backdrop
        if (!coverUrl.isNullOrBlank()) {
            Image(
                painter = rememberAsyncImagePainter(coverUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(70.dp)
                    .alpha(if (appearance.themeMode == ThemeMode.LIGHT) 0.15f else 0.32f)
            )
        }

        val overlayHeightFraction = when (appearance.lyricsOverlayPosition) {
            LyricsOverlayPosition.BOTTOM_SHEET -> 0.72f
            LyricsOverlayPosition.OVER_ART -> 0.88f
            LyricsOverlayPosition.SIDE_PANEL -> 0.94f
            LyricsOverlayPosition.FULL_SCREEN -> 1.0f
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(overlayHeightFraction)
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Track Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Collapse Chevron
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Back to Player",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Song Cover Thumbnail
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!coverUrl.isNullOrBlank()) {
                        Image(
                            painter = rememberAsyncImagePainter(
                                ImageRequest.Builder(context)
                                    .data(coverUrl)
                                    .crossfade(true)
                                    .build()
                            ),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Title & Artist
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = songTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artistName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Header Utility Actions: Share, Edit, Typography & Search Lyrics
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (displayLyrics.isNotEmpty()) {
                        IconButton(
                            onClick = { showShareModal = true },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Lyrics",
                                tint = if (showShareModal) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { showLyricsEditor = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit Lyrics",
                            tint = if (showLyricsEditor) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { showTypographyControls = !showTypographyControls },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatSize,
                            contentDescription = "Typography",
                            tint = if (showTypographyControls) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = { showSearchSheet = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search Lyrics",
                            tint = primaryColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Typography Controls Drawer
            AnimatedVisibility(visible = showTypographyControls) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Font Size", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${customFontSizeSp.toInt()} sp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryColor)
                        }
                        Slider(
                            value = customFontSizeSp,
                            onValueChange = { customFontSizeSp = it },
                            valueRange = 16f..34f,
                            colors = SliderDefaults.colors(thumbColor = primaryColor, activeTrackColor = primaryColor)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Line Spacing", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(String.format("%.1fx", lineSpacingMultiplier), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primaryColor)
                        }
                        Slider(
                            value = lineSpacingMultiplier,
                            onValueChange = { lineSpacingMultiplier = it },
                            valueRange = 1.0f..1.8f,
                            colors = SliderDefaults.colors(thumbColor = primaryColor, activeTrackColor = primaryColor)
                        )
                    }
                }
            }

            // 2. Synchronized Lyrics Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                if (displayLyrics.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = primaryColor.copy(alpha = 0.9f),
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = "No lyrics available yet",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Search online providers to load synced lyrics for this track.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Button(
                            onClick = { showSearchSheet = true },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Search Lyrics Online", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 48.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy((18f * lineSpacingMultiplier).dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(displayLyrics, key = { index, line -> "${index}_${line.startTimeMs}" }) { index, line ->
                            val isActive = index == activeIndex

                            val isVocalLane = appearance.lyricsVisualStyle == LyricsVisualStyle.VOCAL_BUBBLE_LANES
                            val isWordSwept = appearance.lyricsVisualStyle == LyricsVisualStyle.WORD_SWEPT_GLOW
                            val isRightAligned = isVocalLane && index % 2 == 1
                            val lineTextAlign = if (isRightAligned) TextAlign.End else TextAlign.Start
                            val scale by animateFloatAsState(
                                targetValue = if (isActive && !appearance.reduceAnimation) {
                                    if (isWordSwept) 1.04f else 1.02f
                                } else 1.0f,
                                label = "lyricScale"
                            )

                            val textColor = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = if (isWordSwept) 0.35f else 0.48f)
                            }

                            Column(
                                horizontalAlignment = if (isRightAligned) Alignment.End else Alignment.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scale(scale)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSeekTo(line.startTimeMs)
                                    }
                                    .padding(
                                        start = if (isRightAligned) 24.dp else 0.dp,
                                        end = if (isVocalLane && index % 2 == 0) 24.dp else 0.dp,
                                        top = 4.dp,
                                        bottom = 4.dp
                                    )
                            ) {
                                Text(
                                    text = line.text,
                                    fontSize = customFontSizeSp.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = textColor,
                                    textAlign = lineTextAlign,
                                    lineHeight = (customFontSizeSp * 1.38f).sp,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val showTranslation = !line.translation.isNullOrBlank() &&
                                    !lyricsManager.looksLikeHtml(line.translation) &&
                                    (appearance.enableAiTranslation || appearance.lyricsAutoTranslate || appearance.lyricsAutoRomanize)
                                if (showTranslation) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = line.translation,
                                        fontSize = (customFontSizeSp * 0.72f).sp,
                                        lineHeight = (customFontSizeSp * 1.0f).sp,
                                        textAlign = lineTextAlign,
                                        color = if (isActive) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Bottom Playback Controls Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp)
            ) {
                // Seek Bar & Time
                Slider(
                    value = progressFraction,
                    onValueChange = { frac ->
                        val targetMs = (frac * durationMs).toLong()
                        onSeekTo(targetMs)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = primaryColor,
                        activeTrackColor = primaryColor,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = formattedCurrentTime, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = formattedDuration, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Transport Buttons (Prev, Play/Pause, Next)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSkipPrevious()
                        },
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    // Play/Pause Big Circle
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .scale(playPauseScale)
                            .clip(CircleShape)
                            .background(primaryColor)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPlayPause()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSkipNext()
                        },
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "Next",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }
        }
    }

    // 4. Lyrics Online Search Sheet (ArchiveTune Multi-Provider style)
    if (showShareModal && displayLyrics.isNotEmpty()) {
        LyricsShareModal(
            lyrics = displayLyrics,
            activeIndex = activeIndex,
            songTitle = songTitle,
            artistName = artistName,
            coverUrl = coverUrl,
            onDismiss = { showShareModal = false },
        )
    }

    if (showLyricsEditor) {
        LyricsEditorDialog(
            initialLines = lyrics,
            currentPositionMs = currentPositionMs,
            onSave = { updated -> onLyricsUpdated(updated) },
            onDismiss = { showLyricsEditor = false }
        )
    }

    if (showSearchSheet) {
        LyricsSearchDialog(
            initialQuery = "$songTitle $artistName".trim(),
            lyricsManager = lyricsManager,
            onDismiss = { showSearchSheet = false },
            onSelectResult = { selectedResult ->
                scope.launch {
                    val rawSynced = selectedResult.syncedLyrics
                    if (!rawSynced.isNullOrBlank()) {
                        val parsed = lyricsManager.parseLrcLines(rawSynced)
                        onLyricsUpdated(parsed)
                        Toast.makeText(context, "Loaded synced lyrics from ${selectedResult.providerName}", Toast.LENGTH_SHORT).show()
                    } else if (!selectedResult.plainLyrics.isNullOrBlank()) {
                        val plainLines = selectedResult.plainLyrics.lines().filter { it.isNotBlank() }.mapIndexed { idx, line ->
                            LyricsLine(startTimeMs = idx * 3000L, text = line.trim())
                        }
                        onLyricsUpdated(plainLines)
                        Toast.makeText(context, "Loaded plain lyrics from ${selectedResult.providerName}", Toast.LENGTH_SHORT).show()
                    } else {
                        val fetched = lyricsManager.fetchSyncedLines(
                            selectedResult.trackName,
                            selectedResult.artistName,
                            selectedResult.durationSec
                        )
                        if (fetched.isNotEmpty()) {
                            onLyricsUpdated(fetched)
                            Toast.makeText(context, "Loaded lyrics from ${selectedResult.providerName}", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to load lyrics", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showSearchSheet = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchDialog(
    initialQuery: String,
    lyricsManager: SyncedLyricsManager,
    onDismiss: () -> Unit,
    onSelectResult: (LyricsSearchResult) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery) }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<LyricsSearchResult>>(emptyList()) }
    var expandedResultId by remember { mutableStateOf<String?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary

    fun doSearch() {
        if (query.isNotBlank()) {
            scope.launch {
                isSearching = true
                results = lyricsManager.searchOnlineLyrics(query)
                isSearching = false
            }
        }
    }

    LaunchedEffect(Unit) {
        doSearch()
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // ArchiveTune-style Sage Green Header
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 14.dp, end = 8.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Search lyrics",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = when {
                                    isSearching -> "Searching providers..."
                                    results.isEmpty() -> "No lyrics found"
                                    else -> "Found ${results.size} results"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            IconButton(
                                onClick = { doSearch() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refetch",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Search query input field
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search title, artist or album...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = {
                        IconButton(onClick = { doSearch() }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = primaryColor)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = primaryColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Results list
                if (isSearching && results.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = primaryColor, modifier = Modifier.size(36.dp))
                    }
                } else if (results.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            "No lyrics found for this query.\nTry searching by artist and track name.",
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        itemsIndexed(results) { _, result ->
                            val isExpanded = expandedResultId == result.id
                            val containerColor = if (isExpanded) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            }
                            val contentColor = if (isExpanded) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            val lyricsTypeLabel = when {
                                result.isWordSynced -> "Word Sync"
                                result.isLineSynced -> "Synced"
                                else -> "Plain"
                            }

                            Surface(
                                onClick = { onSelectResult(result) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                                shape = RoundedCornerShape(20.dp),
                                color = containerColor,
                                contentColor = contentColor,
                                border = if (isExpanded) androidx.compose.foundation.BorderStroke(1.5.dp, primaryColor)
                                         else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    // Row: Type Icon + Provider / Type + Expand Chevron
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isExpanded) primaryColor else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = when {
                                                        result.isWordSynced -> Icons.Rounded.MusicNote
                                                        result.isLineSynced -> Icons.Rounded.Sync
                                                        else -> Icons.Rounded.FormatAlignLeft
                                                    },
                                                    contentDescription = null,
                                                    tint = if (isExpanded) MaterialTheme.colorScheme.onPrimary else primaryColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = result.providerName,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = contentColor.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${result.trackName} • $lyricsTypeLabel",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = contentColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                expandedResultId = if (isExpanded) null else result.id
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = "Expand",
                                                tint = contentColor
                                            )
                                        }
                                    }

                                    // Preview content
                                    if (result.preview.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = result.preview,
                                            maxLines = if (isExpanded) 8 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = contentColor.copy(alpha = 0.85f),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Metadata Pills Row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Pill 1: Sync type
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isExpanded) MaterialTheme.colorScheme.surface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Info,
                                                    contentDescription = null,
                                                    tint = contentColor.copy(alpha = 0.75f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = lyricsTypeLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = contentColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        // Pill 2: Line & char stats
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isExpanded) MaterialTheme.colorScheme.surface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.TextFields,
                                                    contentDescription = null,
                                                    tint = contentColor.copy(alpha = 0.75f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${result.lineCount} lines • ${result.characterCount} chars",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = contentColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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
        }
    }
}
