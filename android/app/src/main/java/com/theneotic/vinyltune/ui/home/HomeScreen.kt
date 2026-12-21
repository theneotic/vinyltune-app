package com.theneotic.vinyltune.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.appicon.VinyltuneAppIcon
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.ui.theme.HomeGridDensity
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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
    currentSong: SongEntity? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current

    val onlineRepo = remember { OnlineMusicRepository(context) }
    var remoteQuickPicks by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var remoteTrending by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var selectedMood by remember { mutableStateOf<String?>(null) }
    var quickPicksCardMode by remember(appearance.homeGridDensity) {
        mutableStateOf(appearance.homeGridDensity != HomeGridDensity.LIST)
    }

    val curatedHits = remember {
        listOf(
            SongEntity("PsO6ZnUZI0g", "Stronger", "kanye", "Kanye West", "Graduation", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/PsO6ZnUZI0g/hqdefault.jpg")),
            SongEntity("4NRXx6U8ABQ", "Blinding Lights", "weeknd", "The Weeknd", "After Hours", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg")),
            SongEntity("5NV6Rdv1a3I", "Get Lucky", "daftpunk", "Daft Punk ft. Pharrell", "Random Access Memories", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg")),
            SongEntity("T6eK-2OQtew", "Not Like Us", "kendrick", "Kendrick Lamar", "Not Like Us", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/T6eK-2OQtew/hqdefault.jpg")),
            SongEntity("d5gf9dXbPi0", "BIRDS OF A FEATHER", "billie", "Billie Eilish", "HIT ME HARD AND SOFT", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/d5gf9dXbPi0/hqdefault.jpg")),
            SongEntity("ic8j13piAhQ", "Cruel Summer", "taylor", "Taylor Swift", "Lover", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/ic8j13piAhQ/hqdefault.jpg")),
            SongEntity("bpOSxM0rNPM", "Do I Wanna Know?", "arctic", "Arctic Monkeys", "AM", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/bpOSxM0rNPM/hqdefault.jpg")),
            SongEntity("fJ9rUzIMcZQ", "Bohemian Rhapsody", "queen", "Queen", "A Night at the Opera", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/fJ9rUzIMcZQ/hqdefault.jpg")),
            SongEntity("Y3ywic_-zYs", "Dreams", "fleetwood", "Fleetwood Mac", "Rumours", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/Y3ywic_-zYs/hqdefault.jpg")),
            SongEntity("_FrOQC-zEog", "Comfortably Numb", "pinkfloyd", "Pink Floyd", "The Wall", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/_FrOQC-zEog/hqdefault.jpg")),
            SongEntity("Zi_XLOBDo_Y", "Billie Jean", "mj", "Michael Jackson", "Thriller", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/Zi_XLOBDo_Y/hqdefault.jpg")),
            SongEntity("TUVcZfQe-Kw", "Levitating", "dualipa", "Dua Lipa", "Future Nostalgia", coverUrl = highResArtworkUrl("https://i.ytimg.com/vi/TUVcZfQe-Kw/hqdefault.jpg")),
        )
    }

    val moodChips = remember(appearance.showHomePodcasts) {
        if (appearance.showHomePodcasts) {
            listOf("Podcasts", "Energize", "Workout", "Relax", "Feel good", "Focus", "Romance", "Commute")
        } else {
            listOf("Energize", "Workout", "Relax", "Feel good", "Focus", "Romance", "Commute")
        }
    }

    suspend fun loadHomeFeed(forceMood: String? = selectedMood) {
        isRefreshing = true
        try {
            if (forceMood == null) {
                val discovery = onlineRepo.fetchHomeSections(activeAccount?.cookie)
                if (discovery.quickPicks.isNotEmpty()) {
                    remoteQuickPicks = discovery.quickPicks.distinctBy { it.songId }
                    remoteTrending = discovery.trending.distinctBy { it.songId }
                } else if (remoteQuickPicks.isEmpty()) {
                    remoteQuickPicks = curatedHits.take(8)
                    remoteTrending = curatedHits.drop(4)
                }
            } else {
                val query = when (forceMood) {
                    "Podcasts" -> "Top Music Podcasts"
                    "Energize" -> "High Energy Hits"
                    "Workout" -> "Workout Pump Hits"
                    "Relax" -> "Acoustic Relax Chill"
                    "Feel good" -> "Feel Good Upbeat Pop"
                    "Focus" -> "Deep Focus Study Instrumental"
                    "Romance" -> "Romantic Love Hits"
                    "Commute" -> "Road Trip Driving Hits"
                    else -> "$forceMood Hits"
                }
                val res = onlineRepo.searchOnline(query, activeAccount?.cookie).distinctBy { it.songId }
                if (res.isNotEmpty()) {
                    remoteQuickPicks = res.take(12)
                    remoteTrending = res.drop(8).take(12)
                }
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(activeAccount?.cookie, songs.size) {
        if (remoteQuickPicks.isEmpty()) {
            loadHomeFeed(forceMood = null)
        }
    }

    val lazyListState = rememberLazyListState()
    val quickPicksListState = rememberLazyListState()
    val forgottenFavoritesListState = rememberLazyListState()
    val trendingListState = rememberLazyListState()

    var moodJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun onMoodSelected(chip: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val nextMood = if (selectedMood == chip) null else chip
        selectedMood = nextMood
        moodJob?.cancel()
        moodJob = scope.launch {
            loadHomeFeed(nextMood)
            runCatching { quickPicksListState.scrollToItem(0) }
            runCatching { trendingListState.scrollToItem(0) }
            runCatching { lazyListState.animateScrollToItem(0) }
        }
    }

    if (selectedMood != null) {
        BackHandler {
            val prev = selectedMood
            selectedMood = null
            if (prev != null) scope.launch { loadHomeFeed(null) }
        }
    }

    val displayQuickPicks = remember(songs, remoteQuickPicks, selectedMood) {
        if (selectedMood != null && remoteQuickPicks.isNotEmpty()) {
            remoteQuickPicks
        } else {
            val played = songs.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
            when {
                remoteQuickPicks.isNotEmpty() -> remoteQuickPicks
                played.isNotEmpty() -> played.take(16)
                songs.isNotEmpty() -> songs.take(16)
                else -> curatedHits
            }
        }.distinctBy { it.songId }
    }

    val displaySpeedDial = remember(songs, displayQuickPicks) {
        val quickTopIds = displayQuickPicks.take(3).map { it.songId }.toSet()
        val liked = songs.filter { it.isLiked && it.songId !in quickTopIds }
        val others = songs
            .filter { it.songId !in quickTopIds && !it.isLiked }
            .sortedByDescending { it.totalPlayTimeMs }
        val combined = (liked + others).distinctBy { it.songId }.take(26)
        combined.ifEmpty { curatedHits.take(9) }
    }

    val displayKeepListening = remember(songs) {
        val recent = songs
            .filter { (it.lastPlayedAt ?: 0L) > 0L }
            .sortedByDescending { it.lastPlayedAt ?: 0L }
        when {
            recent.isNotEmpty() -> recent.take(12)
            songs.size > 4 -> songs.drop(4).take(10)
            else -> curatedHits.drop(3).take(8)
        }.distinctBy { it.songId }
    }

    val displayForgottenFavorites = remember(songs, remoteTrending) {
        val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 3600 * 1000)
        val localForgotten = songs.filter {
            (it.playCount > 0 || it.isLiked) &&
                ((it.lastPlayedAt ?: 0L) == 0L || (it.lastPlayedAt ?: 0L) < sevenDaysAgo)
        }.sortedByDescending { it.playCount }.take(16)
        localForgotten.ifEmpty { remoteTrending.take(12) }.distinctBy { it.songId }
    }

    val displayTrending = remember(remoteTrending, displayForgottenFavorites) {
        remoteTrending.filterNot { tr -> displayForgottenFavorites.any { it.songId == tr.songId } }
            .distinctBy { it.songId }
            .take(16)
    }

    val displayArtistShelves = remember(songs) {
        songs.groupBy { it.artistName.trim() }
            .filter { it.key.isNotBlank() && it.value.size >= 2 }
            .entries
            .sortedByDescending { entry -> entry.value.sumOf { it.playCount } }
            .take(6)
            .map { it.key to it.value.distinctBy { s -> s.songId } }
    }

    val toggleOrFallback: () -> Unit = {
        onTogglePlayPause?.invoke() ?: Unit
    }

    val primaryGlow = MaterialTheme.colorScheme.primaryContainer
    val tertiaryGlow = MaterialTheme.colorScheme.tertiaryContainer

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Ambient tonal radial glow behind the top header & hero section
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val primaryBrush = Brush.radialGradient(
                        0f to primaryGlow.copy(alpha = 0.52f),
                        1f to Color.Transparent,
                        center = Offset(size.width * 0.12f, size.height * 0.14f),
                        radius = size.height * 0.72f,
                    )
                    val tertiaryBrush = Brush.radialGradient(
                        0f to tertiaryGlow.copy(alpha = 0.40f),
                        1f to Color.Transparent,
                        center = Offset(size.width * 0.94f, size.height * 0.34f),
                        radius = size.height * 0.52f,
                    )
                    onDrawBehind {
                        drawRect(primaryBrush)
                        drawRect(tertiaryBrush)
                    }
                },
        )

        if (isLoading && songs.isEmpty() && displayQuickPicks.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(32.dp),
                ) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                    Text(
                        text = "Loading your home feed…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { scope.launch { loadHomeFeed(selectedMood) } },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = lazyListState,
                    contentPadding = PaddingValues(bottom = 128.dp),
                    modifier = Modifier
                        .widthIn(max = HomeFeedMaxWidth)
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    // 1. Top Brand Header with morphing scalloped badge & translucent action buttons
                    item(key = "home_top_header", contentType = "top_header") {
                        HomeTopHeaderBar(
                            isPlaying = isPlaying,
                            activeAccount = activeAccount,
                            activeIcon = activeIcon,
                            onOpenIconPack = { onOpenIconPack?.invoke() ?: onOpenSettings() },
                            onOpenSearch = onOpenSearch,
                            onOpenAccountSync = onOpenAccountSync,
                            onOpenSettings = onOpenSettings,
                        )
                    }

                    // 2. Category / Mood Filter Chips + live loading bar
                    if (appearance.showHomeMoodsGenres) {
                        item(key = "home_category_chips", contentType = "category_chips") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HomeCategoryChips(
                                    chips = moodChips,
                                    selectedChip = selectedMood,
                                    onChipSelected = ::onMoodSelected,
                                )
                                if (isRefreshing && selectedMood != null) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 2.dp)
                                            .height(2.5.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    )
                                }
                            }
                        }
                    }

                    // 3. Quick Picks (Hero Centered Carousel ↔ 4-Row Stacked Shelf)
                    if (appearance.showHomeQuickPicks && displayQuickPicks.isNotEmpty()) {
                        item(key = "home_quick_picks_header", contentType = "section_header") {
                            HomeSectionHeader(
                                title = selectedMood ?: "Quick picks",
                                actionContent = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PlayAllTonalButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onPlayQueue?.invoke(displayQuickPicks, 0)
                                                    ?: onSongSelected(displayQuickPicks.first())
                                            },
                                        )
                                        QuickPicksDisplayToggle(
                                            cardMode = quickPicksCardMode,
                                            onToggle = { quickPicksCardMode = !quickPicksCardMode },
                                        )
                                    }
                                },
                            )
                        }
                        item(key = "home_quick_picks", contentType = "quick_picks") {
                            if (quickPicksCardMode) {
                                QuickPicksHeroCarousel(
                                    songs = displayQuickPicks,
                                    currentSongId = currentSong?.songId,
                                    isPlaying = isPlaying,
                                    haptic = haptic,
                                    onSongClick = { song, idx ->
                                        onPlayQueue?.invoke(displayQuickPicks, idx) ?: onSongSelected(song)
                                    },
                                    onTogglePlayPause = toggleOrFallback,
                                )
                            } else {
                                SongStackShelf(
                                    songs = displayQuickPicks,
                                    state = quickPicksListState,
                                    currentSongId = currentSong?.songId,
                                    isPlaying = isPlaying,
                                    keyPrefix = "qp",
                                    haptic = haptic,
                                    onSongClick = { song, idx ->
                                        onPlayQueue?.invoke(displayQuickPicks, idx) ?: onSongSelected(song)
                                    },
                                    onTogglePlayPause = toggleOrFallback,
                                )
                            }
                        }
                    }

                    // 4. Speed Dial (Paginated 3×3 Square Tile Card + Cookie Shuffle Tile)
                    if (appearance.showHomeTopPicksCanvas && displaySpeedDial.isNotEmpty()) {
                        sectionSpacer("speed_dial")
                        item(key = "home_speed_dial_header", contentType = "section_header") {
                            HomeSectionHeader(title = "Speed dial")
                        }
                        item(key = "home_speed_dial", contentType = "speed_dial") {
                            SpeedDialPagerSection(
                                songs = displaySpeedDial,
                                currentSongId = currentSong?.songId,
                                isPlaying = isPlaying,
                                haptic = haptic,
                                onSongClick = { song, idx ->
                                    onPlayQueue?.invoke(displaySpeedDial, idx) ?: onSongSelected(song)
                                },
                                onTogglePlayPause = toggleOrFallback,
                            )
                        }
                    }

                    // 5. Keep Listening (Rounded surfaceContainer square cards w/ corner Play FAB)
                    if (appearance.showHomeRecentPlays && displayKeepListening.isNotEmpty()) {
                        sectionSpacer("keep_listening")
                        item(key = "home_keep_listening_header", contentType = "section_header") {
                            HomeSectionHeader(title = "Keep listening")
                        }
                        item(key = "home_keep_listening", contentType = "media_shelf") {
                            KeepListeningShelf(
                                songs = displayKeepListening,
                                currentSongId = currentSong?.songId,
                                isPlaying = isPlaying,
                                haptic = haptic,
                                onSongClick = { song, idx ->
                                    onPlayQueue?.invoke(displayKeepListening, idx) ?: onSongSelected(song)
                                },
                                onTogglePlayPause = toggleOrFallback,
                            )
                        }
                    }

                    // 6. Account / Your Playlists Container Card
                    if (playlists.isNotEmpty()) {
                        sectionSpacer("account_playlists")
                        item(key = "home_account_playlists", contentType = "media_shelf") {
                            AccountPlaylistsCard(
                                playlists = playlists,
                                activeAccount = activeAccount,
                                haptic = haptic,
                                onAccountClick = onOpenAccountSync,
                                onPlaylistClick = { pl -> onPlaylistSelected?.invoke(pl) },
                            )
                        }
                    }

                    // 7. Forgotten Favorites (4-Row Snapped SongStackShelf)
                    if (displayForgottenFavorites.isNotEmpty()) {
                        sectionSpacer("forgotten_favorites")
                        item(key = "home_forgotten_favorites_header", contentType = "section_header") {
                            HomeSectionHeader(
                                title = "Forgotten favorites",
                                actionContent = {
                                    PlayAllTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPlayQueue?.invoke(displayForgottenFavorites, 0)
                                                ?: onSongSelected(displayForgottenFavorites.first())
                                        },
                                    )
                                },
                            )
                        }
                        item(key = "home_forgotten_favorites", contentType = "song_shelf") {
                            SongStackShelf(
                                songs = displayForgottenFavorites,
                                state = forgottenFavoritesListState,
                                currentSongId = currentSong?.songId,
                                isPlaying = isPlaying,
                                keyPrefix = "ff",
                                haptic = haptic,
                                onSongClick = { song, idx ->
                                    onPlayQueue?.invoke(displayForgottenFavorites, idx) ?: onSongSelected(song)
                                },
                                onTogglePlayPause = toggleOrFallback,
                            )
                        }
                    }

                    // 8. Similar / Artist 2×2 Discovery Decks
                    if (displayArtistShelves.isNotEmpty()) {
                        sectionSpacer("artist_decks")
                        item(key = "home_artist_decks", contentType = "discovery_decks") {
                            ArtistDiscoveryDecksShelf(
                                shelves = displayArtistShelves,
                                currentSongId = currentSong?.songId,
                                isPlaying = isPlaying,
                                haptic = haptic,
                                onSongClick = { queue, idx ->
                                    onPlayQueue?.invoke(queue, idx) ?: onSongSelected(queue[idx])
                                },
                                onTogglePlayPause = toggleOrFallback,
                            )
                        }
                    }

                    // 9. Trending / Remote Discovery 4-Row Stack
                    if (displayTrending.isNotEmpty()) {
                        sectionSpacer("trending")
                        item(key = "home_trending_header", contentType = "section_header") {
                            HomeSectionHeader(
                                label = "Trending now",
                                title = "Recommended for you",
                                onClick = onOpenSearch,
                            )
                        }
                        item(key = "home_trending", contentType = "song_shelf") {
                            SongStackShelf(
                                songs = displayTrending,
                                state = trendingListState,
                                currentSongId = currentSong?.songId,
                                isPlaying = isPlaying,
                                keyPrefix = "tr",
                                haptic = haptic,
                                onSongClick = { song, idx ->
                                    onPlayQueue?.invoke(displayTrending, idx) ?: onSongSelected(song)
                                },
                                onTogglePlayPause = toggleOrFallback,
                            )
                        }
                    }

                    // 10. Optional Listening Insights Summary Card
                    if (appearance.showHomeInsightsCard && songs.isNotEmpty()) {
                        sectionSpacer("insights")
                        item(key = "home_insights", contentType = "insights_card") {
                            val totalPlays = songs.sumOf { it.playCount }
                            val totalMins = songs.sumOf { it.totalPlayTimeMs } / 60_000L
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = HomeCardExtraLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Listening insights",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "$totalPlays plays • ${totalMins}m spun",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${songs.size} tracks in your library",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, HomeCardLarge),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoGraph,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (displayQuickPicks.isEmpty() && displaySpeedDial.isEmpty() && !isRefreshing) {
                        item(key = "home_empty", contentType = "empty") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 64.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(56.dp),
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "No recommendations yet",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = { scope.launch { loadHomeFeed(null) } }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.sectionSpacer(key: String) {
    item(
        key = "home_section_spacer_$key",
        contentType = "section_spacer",
    ) {
        Spacer(Modifier.height(HomeSectionSpacing))
    }
}
