package com.theneotic.vinyltune.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Brush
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
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.appicon.VinyltuneAppIcon
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun HomeScreen(
    songs: List<SongEntity>,
    playlists: List<PlaylistEntity> = emptyList(),
    activeAccount: YouTubeAccountEntity?,
    isLoading: Boolean,
    onSongSelected: (SongEntity) -> Unit,
    onPlayQueue: ((List<SongEntity>, Int) -> Unit)? = null,
    onPlaylistSelected: ((PlaylistEntity) -> Unit)? = null,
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

    // Curated high-fidelity global hits with verified playable video IDs
    val curatedHits = remember {
        listOf(
            SongEntity(
                songId = "PsO6ZnUZI0g",
                title = "Stronger",
                artistId = "kanye",
                artistName = "Kanye West",
                albumTitle = "Graduation",
                coverUrl = "https://i.ytimg.com/vi/PsO6ZnUZI0g/hqdefault.jpg"
            ),
            SongEntity(
                songId = "4NRXx6U8ABQ",
                title = "Blinding Lights",
                artistId = "weeknd",
                artistName = "The Weeknd",
                albumTitle = "After Hours",
                coverUrl = "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg"
            ),
            SongEntity(
                songId = "5NV6Rdv1a3I",
                title = "Get Lucky",
                artistId = "daftpunk",
                artistName = "Daft Punk ft. Pharrell",
                albumTitle = "Random Access Memories",
                coverUrl = "https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg"
            ),
            SongEntity(
                songId = "T6eK-2OQtew",
                title = "Not Like Us",
                artistId = "kendrick",
                artistName = "Kendrick Lamar",
                albumTitle = "Not Like Us",
                coverUrl = "https://i.ytimg.com/vi/T6eK-2OQtew/hqdefault.jpg"
            ),
            SongEntity(
                songId = "d5gf9dXbPi0",
                title = "BIRDS OF A FEATHER",
                artistId = "billie",
                artistName = "Billie Eilish",
                albumTitle = "HIT ME HARD AND SOFT",
                coverUrl = "https://i.ytimg.com/vi/d5gf9dXbPi0/hqdefault.jpg"
            ),
            SongEntity(
                songId = "ic8j13piAhQ",
                title = "Cruel Summer",
                artistId = "taylor",
                artistName = "Taylor Swift",
                albumTitle = "Lover",
                coverUrl = "https://i.ytimg.com/vi/ic8j13piAhQ/hqdefault.jpg"
            ),
            SongEntity(
                songId = "bpOSxM0rNPM",
                title = "Do I Wanna Know?",
                artistId = "arctic",
                artistName = "Arctic Monkeys",
                albumTitle = "AM",
                coverUrl = "https://i.ytimg.com/vi/bpOSxM0rNPM/hqdefault.jpg"
            ),
            SongEntity(
                songId = "fJ9rUzIMcZQ",
                title = "Bohemian Rhapsody",
                artistId = "queen",
                artistName = "Queen",
                albumTitle = "A Night at the Opera",
                coverUrl = "https://i.ytimg.com/vi/fJ9rUzIMcZQ/hqdefault.jpg"
            ),
            SongEntity(
                songId = "Y3ywic_-zYs",
                title = "Dreams",
                artistId = "fleetwood",
                artistName = "Fleetwood Mac",
                albumTitle = "Rumours",
                coverUrl = "https://i.ytimg.com/vi/Y3ywic_-zYs/hqdefault.jpg"
            ),
            SongEntity(
                songId = "_FrOQC-zEog",
                title = "Comfortably Numb",
                artistId = "pinkfloyd",
                artistName = "Pink Floyd",
                albumTitle = "The Wall",
                coverUrl = "https://i.ytimg.com/vi/_FrOQC-zEog/hqdefault.jpg"
            ),
            SongEntity(
                songId = "Zi_XLOBDo_Y",
                title = "Billie Jean",
                artistId = "mj",
                artistName = "Michael Jackson",
                albumTitle = "Thriller",
                coverUrl = "https://i.ytimg.com/vi/Zi_XLOBDo_Y/hqdefault.jpg"
            ),
            SongEntity(
                songId = "TUVcZfQe-Kw",
                title = "Levitating",
                artistId = "dualipa",
                artistName = "Dua Lipa",
                albumTitle = "Future Nostalgia",
                coverUrl = "https://i.ytimg.com/vi/TUVcZfQe-Kw/hqdefault.jpg"
            )
        )
    }

    // ArchiveTune mood chips
    val moodChips = remember(appearance.showHomePodcasts) {
        if (appearance.showHomePodcasts) listOf("Podcasts", "Romance", "Relax", "Feel good", "Workout", "Focus")
        else listOf("Romance", "Relax", "Feel good", "Workout", "Focus")
    }
    val densitySpacing = when (appearance.homeGridDensity) {
        HomeGridDensity.LIST -> 8.dp
        HomeGridDensity.GRID_2COL -> 12.dp
        HomeGridDensity.GRID_3COL -> 8.dp
        HomeGridDensity.LARGE_CAROUSEL -> 16.dp
    }
    var selectedMood by remember { mutableStateOf<String?>(null) }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Late Night Listening"
        }
    }

    // Fetch initial discovery feed
    LaunchedEffect(activeAccount?.cookie, songs.size) {
        if (remoteQuickPicks.isEmpty()) {
            isDiscoveryLoading = true
            val discovery = onlineRepo.fetchHomeSections(activeAccount?.cookie)
            if (discovery.quickPicks.isNotEmpty()) {
                remoteQuickPicks = discovery.quickPicks
                remoteTrending = discovery.trending
            } else {
                remoteQuickPicks = curatedHits.take(6)
                remoteTrending = curatedHits.drop(6)
            }
            isDiscoveryLoading = false
        }
    }

    fun onMoodClicked(mood: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        selectedMood = if (selectedMood == mood) null else mood
        scope.launch {
            isDiscoveryLoading = true
            val query = when (selectedMood) {
                "Podcasts" -> "Top Music Podcasts"
                "Romance" -> "Romantic Love Hits"
                "Relax" -> "Acoustic Relax Chill"
                "Feel good" -> "Feel Good Upbeat Pop"
                "Workout" -> "High Energy Workout Hits"
                "Focus" -> "Deep Focus Study Instrumental"
                null -> "Top Global Hits"
                else -> "$mood Hits"
            }
            val res = onlineRepo.searchOnline(query, activeAccount?.cookie)
            if (res.isNotEmpty()) {
                remoteQuickPicks = res.take(10)
                remoteTrending = res.drop(10).take(10)
            }
            isDiscoveryLoading = false
        }
    }

    // ==========================================
    // DISTINCT & RICH DATA SECTION PARTITIONING
    // ==========================================

    // 1. Quick Picks: Top played songs from library (if available), or remote picks, or curated hits
    val displayQuickPicks = remember(songs, remoteQuickPicks) {
        val playedSongs = songs.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
        if (playedSongs.isNotEmpty()) {
            playedSongs.take(10)
        } else if (remoteQuickPicks.isNotEmpty()) {
            remoteQuickPicks
        } else if (songs.isNotEmpty()) {
            songs.take(10)
        } else {
            curatedHits.take(6)
        }
    }

    // 2. Speed Dial (3x3 grid): Liked songs or highest playtime tracks distinct from top 3 quick picks
    val displaySpeedDial = remember(songs, displayQuickPicks) {
        val quickPickIds = displayQuickPicks.take(3).map { it.songId }.toSet()
        val liked = songs.filter { it.isLiked && it.songId !in quickPickIds }
        if (liked.size >= 9) {
            liked.take(9)
        } else {
            val remaining = songs.filter { it.songId !in quickPickIds && it !in liked }
                .sortedByDescending { it.totalPlayTimeMs }
            (liked + remaining).take(9).ifEmpty { curatedHits.take(9) }
        }
    }

    // 3. Keep Listening: Tracks with recorded lastPlayedAt > 0, sorted by most recent
    val displayKeepListening = remember(songs) {
        val recent = songs.filter { (it.lastPlayedAt ?: 0L) > 0 }.sortedByDescending { it.lastPlayedAt ?: 0L }
        if (recent.isNotEmpty()) {
            recent.take(8)
        } else {
            songs.drop(10).take(6).ifEmpty { curatedHits.drop(3).take(6) }
        }
    }

    // 4. Forgotten Favorites: Songs with playCount > 0 or liked, but not played recently (> 7 days)
    val displayForgottenFavorites = remember(songs) {
        val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 3600 * 1000)
        songs.filter {
            (it.playCount > 0 || it.isLiked) && ((it.lastPlayedAt ?: 0L) == 0L || (it.lastPlayedAt ?: 0L) < sevenDaysAgo)
        }.sortedByDescending { it.playCount }.take(12)
    }

    // 5. From Your Artists: Group library songs by top artists
    val displayArtistShelves = remember(songs) {
        songs.groupBy { it.artistName }
            .filter { it.key.isNotBlank() && it.value.size >= 2 }
            .entries
            .sortedByDescending { it.value.sumOf { s -> s.playCount } }
            .take(4)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        // 1. ArchiveTune Top Header Bar with Action Icons
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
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
                            } else {
                                val res = activeIcon?.heroDrawableResId ?: activeIcon?.iconDrawableResId ?: 0
                                ColorExtractor.extractColorFromDrawable(context, res)
                            }
                        } catch (_: Exception) {
                            null
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .shadow(
                                elevation = 4.dp,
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
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentColor ?: MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeAccount?.name ?: "Vinyltune",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Action Icons Row
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onOpenAccountSync, modifier = Modifier.size(36.dp)) {
                        if (!activeAccount?.avatarUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(activeAccount.avatarUrl),
                                contentDescription = "Account",
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Sync", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        // 2. ArchiveTune Mood Chips Row
        if (appearance.showHomeMoodsGenres) {
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                items(moodChips) { mood ->
                    val isSelected = mood == selectedMood
                    Surface(
                        onClick = { onMoodClicked(mood) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = mood,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
        }

        // 3. QUICK PICKS Section
        if (appearance.showHomeQuickPicks) {
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "QUICK PICKS",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "START RADIO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable {
                            if (displayQuickPicks.isNotEmpty()) {
                                onPlayQueue?.invoke(displayQuickPicks, 0) ?: onSongSelected(displayQuickPicks.first())
                            }
                        }
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    itemsIndexed(displayQuickPicks) { index, song ->
                        Column(
                            modifier = Modifier
                                .width(150.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPlayQueue?.invoke(displayQuickPicks, index) ?: onSongSelected(song)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(150.dp)
                                    .clip(RoundedCornerShape(artworkRadius.coerceAtLeast(16.dp)))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                if (!song.coverUrl.isNullOrBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(
                                            ImageRequest.Builder(context)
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
                                        modifier = Modifier.size(54.dp).align(Alignment.Center)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(60.dp)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))
                                            )
                                        )
                                    )

                                Box(
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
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
        }

        // 4. SPEED DIAL (ArchiveTune 3x3 Bookmark Grid)
        if (appearance.showHomeTopPicksCanvas && displaySpeedDial.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 26.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SPEED DIAL",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "3×3 GRID",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val rows = displaySpeedDial.chunked(3).take(3)
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rows.forEachIndexed { rIdx, rowSongs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowSongs.forEachIndexed { cIdx, song ->
                                    val flatIdx = rIdx * 3 + cIdx
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPlayQueue?.invoke(displaySpeedDial, flatIdx.coerceIn(displaySpeedDial.indices)) ?: onSongSelected(song)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(60.dp)
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(46.dp)
                                                        .clip(RoundedCornerShape(10.dp))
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
                                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = song.title,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = song.artistName,
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Icon(
                                                imageVector = Icons.Rounded.Bookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 3.dp, end = 3.dp)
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

        // 5. PLAYLISTS FOR YOU (Community & Backup Playlists)
        if (playlists.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    Text(
                        text = "PLAYLISTS FOR YOU",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        items(playlists) { pl ->
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPlaylistSelected?.invoke(pl)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.width(160.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(140.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!pl.coverUrl.isNullOrBlank()) {
                                            Image(
                                                painter = rememberAsyncImagePainter(pl.coverUrl),
                                                contentDescription = pl.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                Icons.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(48.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = pl.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.description ?: "Curated Playlist",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. KEEP LISTENING Section — gated by showHomeRecentPlays
        if (appearance.showHomeRecentPlays && displayKeepListening.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    Text(
                        text = "KEEP LISTENING",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        itemsIndexed(displayKeepListening) { index, song ->
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPlayQueue?.invoke(displayKeepListening, index) ?: onSongSelected(song)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.width(230.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(12.dp))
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
                                                Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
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

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Resume progress bar
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.65f)
                                                .fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. FORGOTTEN FAVORITES Section (ArchiveTune signature feature)
        if (displayForgottenFavorites.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    Text(
                        text = "FORGOTTEN FAVORITES",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        itemsIndexed(displayForgottenFavorites) { index, song ->
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPlayQueue?.invoke(displayForgottenFavorites, index) ?: onSongSelected(song)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.width(180.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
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
                                            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = song.artistName,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // Listening Insights summary card — gated by showHomeInsightsCard
        if (appearance.showHomeInsightsCard && songs.isNotEmpty()) {
            item {
                val totalPlays = songs.sumOf { it.playCount }
                val totalMins = (songs.sumOf { it.totalPlayTimeMs } / 60_000L)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(appearance.customCornerRadiusDp.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("LISTENING INSIGHTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("$totalPlays plays • ${totalMins}m spun", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Section order: ${appearance.homeSectionOrder.take(3).joinToString(" › ") { it.label }}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(modifier = Modifier.width(densitySpacing))
                        Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // 8. FROM YOUR ARTISTS Section
        if (displayArtistShelves.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 24.dp)) {
                    Text(
                        text = "FROM YOUR ARTISTS",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    displayArtistShelves.forEach { (artistName, artistSongs) ->
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = artistName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                itemsIndexed(artistSongs.take(6)) { index, song ->
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPlayQueue?.invoke(artistSongs, index) ?: onSongSelected(song)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                        modifier = Modifier.width(130.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(114.dp)
                                                    .clip(RoundedCornerShape(8.dp))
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
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = song.title,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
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
