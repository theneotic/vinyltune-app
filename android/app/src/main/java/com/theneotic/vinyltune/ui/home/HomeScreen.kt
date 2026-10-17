package com.theneotic.vinyltune.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.ui.component.shimmer.GridItemPlaceholder
import com.theneotic.vinyltune.ui.component.shimmer.ListItemPlaceholder
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Calendar

import com.theneotic.vinyltune.data.appicon.VinyltuneAppIcon

@Composable
fun HomeScreen(
    songs: List<SongEntity>,
    activeAccount: YouTubeAccountEntity?,
    isLoading: Boolean,
    onSongSelected: (SongEntity) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAccountSync: () -> Unit,
    onOpenSettings: () -> Unit,
    activeIcon: VinyltuneAppIcon? = null,
    onOpenIconPack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current
    val artworkRadius = appearance.artworkShape.radius

    val onlineRepo = remember { OnlineMusicRepository(context) }
    var remoteQuickPicks by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var remoteTrending by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var isDiscoveryLoading by remember { mutableStateOf(false) }

    var selectedChip by remember { mutableStateOf("All") }
    val categoryChips = listOf("All", "Late Night", "Focus", "Chill", "Workout", "Vinyl Classics", "Audiophile")

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Late Night Listening"
        }
    }

    // Proactively fetch online discovery feed if local songs are empty or on account switch
    LaunchedEffect(activeAccount?.cookie, songs.size) {
        if (remoteQuickPicks.isEmpty() || songs.isEmpty()) {
            isDiscoveryLoading = true
            val discovery = onlineRepo.fetchHomeSections(activeAccount?.cookie)
            if (discovery.quickPicks.isNotEmpty()) {
                remoteQuickPicks = discovery.quickPicks
                remoteTrending = discovery.trending
            } else {
                // Guaranteed rich discovery fallback
                val hits = onlineRepo.searchOnline("Top Global Hits 2024", activeAccount?.cookie)
                if (hits.isNotEmpty()) {
                    remoteQuickPicks = hits.take(10)
                    remoteTrending = hits.drop(10).take(10)
                }
            }
            isDiscoveryLoading = false
        }
    }

    // React to category chip selection
    fun onChipClicked(chip: String) {
        selectedChip = chip
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (chip != "All") {
            scope.launch {
                isDiscoveryLoading = true
                val query = when (chip) {
                    "Late Night" -> "Late Night Lo-Fi Chill"
                    "Focus" -> "Deep Focus Study Beats"
                    "Chill" -> "Acoustic Chill Vibes"
                    "Workout" -> "Workout Energy Hits"
                    "Vinyl Classics" -> "Classic Rock Vinyl Masters"
                    "Audiophile" -> "Audiophile High Fidelity Music"
                    else -> "$chip Music"
                }
                val results = onlineRepo.searchOnline(query, activeAccount?.cookie)
                if (results.isNotEmpty()) {
                    remoteQuickPicks = results.take(10)
                    remoteTrending = results.drop(10).take(10)
                }
                isDiscoveryLoading = false
            }
        }
    }

    val displayQuickPicks = if (songs.isNotEmpty()) songs.take(10) else remoteQuickPicks
    val displayTrending = if (songs.size > 8) songs.drop(8).take(12) else if (remoteTrending.isNotEmpty()) remoteTrending else remoteQuickPicks
    val displaySpeedDial = if (songs.isNotEmpty()) songs.take(6) else remoteQuickPicks.take(6)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        // 1. Top Header Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val iconRes = try {
                        val res = activeIcon?.heroDrawableResId ?: activeIcon?.iconDrawableResId ?: R.drawable.app_logo
                        if (res != 0 && res != R.mipmap.ic_launcher) res else R.drawable.app_logo
                    } catch (_: Exception) {
                        R.drawable.app_logo
                    }
                    val accentColor = remember(activeIcon) {
                        try {
                            if (!activeIcon?.accentHex.isNullOrBlank()) {
                                Color(android.graphics.Color.parseColor(activeIcon.accentHex))
                            } else null
                        } catch (_: Exception) {
                            null
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(
                                elevation = 6.dp,
                                shape = RoundedCornerShape(10.dp),
                                ambientColor = accentColor ?: MaterialTheme.colorScheme.primary,
                                spotColor = accentColor ?: MaterialTheme.colorScheme.primary
                            )
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                onOpenIconPack?.invoke() ?: onOpenSettings()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = iconRes),
                            contentDescription = activeIcon?.title ?: "Vinyltune Logo",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = greeting,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentColor ?: MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeAccount?.name ?: "Vinyltune",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onOpenAccountSync,
                        modifier = Modifier.size(38.dp)
                    ) {
                        if (!activeAccount?.avatarUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(activeAccount.avatarUrl),
                                contentDescription = "Account",
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Sync", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }

        // 2. Category & Mood Filter Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                items(categoryChips) { chip ->
                    val isSelected = chip == selectedChip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onChipClicked(chip) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = chip,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        // 3. Shimmer Loading Placeholders when initial load
        if ((isLoading || isDiscoveryLoading) && displayQuickPicks.isEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "QUICK PICKS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GridItemPlaceholder(size = 140.dp)
                        GridItemPlaceholder(size = 140.dp)
                        GridItemPlaceholder(size = 140.dp)
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "SPEED DIAL",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    ListItemPlaceholder()
                    ListItemPlaceholder()
                    ListItemPlaceholder()
                }
            }
        } else {
            // Quick Picks Horizontal Carousel
            item {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "QUICK PICKS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "START RADIO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        items(displayQuickPicks) { song ->
                            Column(
                                modifier = Modifier
                                    .width(140.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSongSelected(song)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(140.dp)
                                        .clip(RoundedCornerShape(artworkRadius))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    if (!song.coverUrl.isNullOrBlank()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(
                                                ImageRequest.Builder(LocalContext.current)
                                                    .data(song.coverUrl)
                                                    .crossfade(true)
                                                    .build()
                                            ),
                                            contentDescription = song.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Album,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(52.dp).align(Alignment.Center)
                                        )
                                    }

                                    // Play Badge Overlay
                                    Box(
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = song.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artistName,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Trending Community Playlists & Curated Shelves
            if (displayTrending.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(top = 24.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TRENDING COMMUNITY & DISCOVERY",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            val chunkedPlaylists = displayTrending.chunked(4).take(4)
                            items(chunkedPlaylists) { chunk ->
                                TrendingPlaylistCard(
                                    title = "${chunk.first().artistName} & Radio",
                                    viewCount = "Studio Mix",
                                    tracks = chunk,
                                    onPlayAll = { onSongSelected(chunk.first()) },
                                    onTrackClick = onSongSelected,
                                    artworkRadius = artworkRadius
                                )
                            }
                        }
                    }
                }
            }

            // Speed Dial (Featured tracks grid)
            if (displaySpeedDial.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(top = 28.dp)) {
                        Text(
                            text = "SPEED DIAL",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )

                        displaySpeedDial.forEach { song ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSongSelected(song)
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(artworkRadius.coerceAtMost(12.dp)))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!song.coverUrl.isNullOrBlank()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(song.coverUrl),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.artistName,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Icon(
                                    imageVector = Icons.Rounded.PlayCircleOutline,
                                    contentDescription = "Play",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendingPlaylistCard(
    title: String,
    viewCount: String,
    tracks: List<SongEntity>,
    onPlayAll: () -> Unit,
    onTrackClick: (SongEntity) -> Unit,
    artworkRadius: androidx.compose.ui.unit.Dp = 14.dp
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))),
        modifier = Modifier
            .width(280.dp)
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Cover & Title
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(artworkRadius.coerceAtMost(14.dp)))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    val cover = tracks.firstOrNull()?.coverUrl
                    if (!cover.isNullOrBlank()) {
                        Image(
                            painter = rememberAsyncImagePainter(cover),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = viewCount,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Preview Tracks
            tracks.take(3).forEach { trk ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onTrackClick(trk) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(artworkRadius.coerceAtMost(6.dp)))
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        if (!trk.coverUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(trk.coverUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trk.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = trk.artistName,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action row: Play All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPlayAll,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play All",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onPlayAll,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = "Radio",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
