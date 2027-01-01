package com.theneotic.vinyltune.ui

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.dao.ArtistStatResult
import com.theneotic.vinyltune.core.database.entity.DownloadEntity
import com.theneotic.vinyltune.core.database.entity.MusicRecognitionEntity
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.core.download.VinyltuneDownloadManager
import com.theneotic.vinyltune.core.recognition.AcousticMusicRecognitionEngine
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.data.remote.lyrics.SyncedLyricsManager
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import com.theneotic.vinyltune.ui.auth.YouTubeLoginDialog
import com.theneotic.vinyltune.ui.downloads.DownloadsScreen
import com.theneotic.vinyltune.ui.explore.ExploreScreen
import com.theneotic.vinyltune.ui.home.HomeScreen
import com.theneotic.vinyltune.ui.library.LibraryScreen
import com.theneotic.vinyltune.ui.library.PlaylistDetailView
import com.theneotic.vinyltune.data.appicon.VinyltuneAppIconManager
import com.theneotic.vinyltune.ui.miniplayer.MiniPlayer
import com.theneotic.vinyltune.ui.navigation.AppTab
import com.theneotic.vinyltune.ui.navigation.FloatingNavigationToolbar
import com.theneotic.vinyltune.ui.player.PlayerScreen
import com.theneotic.vinyltune.ui.recognition.MusicRecognitionScreen
import com.theneotic.vinyltune.ui.settings.IconPackSheet
import com.theneotic.vinyltune.ui.settings.SettingsScreen
import com.theneotic.vinyltune.ui.splash.SplashIntroScreen
import com.theneotic.vinyltune.ui.stats.StatsScreen
import com.theneotic.vinyltune.ui.theme.ColorExtractor
import com.theneotic.vinyltune.ui.theme.ThemeRepository
import com.theneotic.vinyltune.ui.theme.VinyltuneAppearance
import com.theneotic.vinyltune.ui.theme.VinyltuneTheme
import com.theneotic.vinyltune.vinyl.model.SurfaceStyle
import com.theneotic.vinyltune.vinyl.palette.AlbumVinylPalette
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager
import com.theneotic.vinyltune.vinyl.ui.CrateDiggingView
import com.theneotic.vinyltune.vinyl.ui.DualDeckDjScreen
import com.theneotic.vinyltune.vinyl.ui.VinylCustomizationSheet
import com.theneotic.vinyltune.vinyl.ui.VinylMiniPlayer
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun VinyltuneApp(
    database: VinyltuneDatabase,
    downloadManager: VinyltuneDownloadManager,
    syncManager: YouTubeSyncManager,
    recognitionEngine: AcousticMusicRecognitionEngine
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val onlineRepo = remember { OnlineMusicRepository(context) }

    // State: Persistent Theme & Appearance
    var appearance by remember { mutableStateOf(ThemeRepository.loadAppearance(context)) }

    // State: Dual-Experience Vinyl Mode
    val experience by VinylModeManager.experience.collectAsState()
    val deckConfig by VinylModeManager.deck.collectAsState()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showVinylStudio by remember { mutableStateOf(false) }
    var currentCoverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var vinylPalette by remember { mutableStateOf(VinylPaletteColors()) }

    // State: App Icon & Pack Customization
    val iconManager = remember { VinyltuneAppIconManager(context) }
    val activeIconId by iconManager.activeIconId.collectAsState()
    val activeIcon = remember(activeIconId) { iconManager.getActiveIcon() }
    var showIconPackSheet by remember { mutableStateOf(false) }

    // State: Splash Intro
    var showSplash by remember { mutableStateOf(true) }

    // State: Navigation & Modals
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showAccountSync by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDownloadsScreen by remember { mutableStateOf(false) }
    var selectedPlaylistForDetail by remember { mutableStateOf<PlaylistEntity?>(null) }

    // Double-tap back press tracking
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    BackHandler {
        when {
            showVinylStudio -> showVinylStudio = false
            showIconPackSheet -> showIconPackSheet = false
            isPlayerExpanded -> isPlayerExpanded = false
            selectedPlaylistForDetail != null -> selectedPlaylistForDetail = null
            showSettings -> showSettings = false
            showDownloadsScreen -> showDownloadsScreen = false
            showAccountSync -> showAccountSync = false
            currentTab != AppTab.HOME -> currentTab = AppTab.HOME
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressTime = now
                    Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // State: Database collections
    var songs by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var likedSongs by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<PlaylistEntity>>(emptyList()) }
    var downloads by remember { mutableStateOf<List<DownloadEntity>>(emptyList()) }
    var activeAccount by remember { mutableStateOf<YouTubeAccountEntity?>(null) }
    var recentRecognitions by remember { mutableStateOf<List<MusicRecognitionEntity>>(emptyList()) }
    var topArtists by remember { mutableStateOf<List<ArtistStatResult>>(emptyList()) }
    var totalPlayTimeMs by remember { mutableStateOf(0L) }
    var totalPlays by remember { mutableStateOf(0) }
    var isLoadingHome by remember { mutableStateOf(true) }

    // State: Playback
    var currentSong by remember { mutableStateOf<SongEntity?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var lyrics by remember { mutableStateOf<List<LyricsLine>>(emptyList()) }
    var isAutoMixEnabled by remember { mutableStateOf(true) }
    var isMiniPlayerDismissed by remember { mutableStateOf(false) }

    val lyricsManager = remember { SyncedLyricsManager(context) }
    var dynamicTrackColor by remember { mutableStateOf<Color?>(null) }

    // Proactively start service if not yet bound (use startService while UI is foreground;
    // Media3 MediaSessionService promotes itself to foreground automatically when playback starts).
    LaunchedEffect(Unit) {
        try {
            val svcIntent = android.content.Intent(context, VinyltunePlaybackService::class.java)
            context.startService(svcIntent)
        } catch (_: Exception) {}
    }

    // Dynamic Theme extraction from currently playing song's artwork (single pass feeds both app theme & vinyl palette)
    LaunchedEffect(currentSong?.songId, currentSong?.coverUrl, currentSong?.localFilePath, appearance.dynamicAlbumColorsEnabled) {
        val song = currentSong
        if (song == null) {
            dynamicTrackColor = null
            currentCoverBitmap = null
            vinylPalette = VinylPaletteColors()
            return@LaunchedEffect
        }
        val url = song.coverUrl
        val bmp = if (!url.isNullOrBlank()) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(256)
                    .build()
                val raw = loader.execute(req).image?.toBitmap()
                if (raw != null && raw.config == Bitmap.Config.HARDWARE) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    raw
                }
            }.getOrNull()
        } else null
        currentCoverBitmap = bmp
        vinylPalette = AlbumVinylPalette.extract(bmp)

        if (appearance.dynamicAlbumColorsEnabled) {
            val extracted = if (bmp != null) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    ColorExtractor.extractThemeColorFromBitmap(bmp)
                }
            } else {
                ColorExtractor.extractPrimaryColor(context, url, song.localFilePath)
            }
            dynamicTrackColor = extracted
        } else {
            dynamicTrackColor = null
        }
    }

    // Synchronized lyrics auto-fetching on track change
    LaunchedEffect(currentSong?.songId) {
        if (currentSong != null) {
            val durationSec = (currentSong!!.durationMs / 1000).toInt()
            val lines = lyricsManager.fetchSyncedLines(currentSong!!.title, currentSong!!.artistName, durationSec)
            lyrics = lines
        } else {
            lyrics = emptyList()
        }
    }

    // Load initial database data
    LaunchedEffect(Unit) {
        coroutineScope.launch {
            val dbSongs = database.songDao().getLibrarySongs()
            songs = dbSongs
            likedSongs = database.songDao().getLikedSongs()
            activeAccount = database.youtubeAccountDao().getActiveAccount()
            totalPlayTimeMs = database.statsDao().getTotalPlayTimeMs() ?: 0L
            totalPlays = database.statsDao().getTotalPlaybackCount()
            topArtists = database.statsDao().getTopArtists(5)
            recentRecognitions = database.musicRecognitionDao().getRecentRecognitions(10)
            isLoadingHome = false

            // Default first track if available
            if (currentSong == null && dbSongs.isNotEmpty()) {
                currentSong = dbSongs.first()
            }
        }

        // Observe downloads
        coroutineScope.launch {
            downloadManager.observeDownloads().collectLatest { dList ->
                downloads = dList
            }
        }

        // Observe playlists
        coroutineScope.launch {
            database.playlistDao().observePlaylists().collectLatest { pList ->
                playlists = pList
            }
        }
    }

    // Reload database collections after backup restoration or account sync
    val reloadLibraryData = {
        coroutineScope.launch {
            songs = database.songDao().getLibrarySongs()
            likedSongs = database.songDao().getLikedSongs()
            playlists = database.playlistDao().getPlaylists()
            activeAccount = database.youtubeAccountDao().getActiveAccount()
            totalPlayTimeMs = database.statsDao().getTotalPlayTimeMs() ?: 0L
            totalPlays = database.statsDao().getTotalPlaybackCount()
            topArtists = database.statsDao().getTopArtists(5)
            recentRecognitions = database.musicRecognitionDao().getRecentRecognitions(10)
        }
        Unit
    }

    // Playback Polling ticker & track change synchronization
    LaunchedEffect(isPlaying, songs) {
        while (true) {
            val service = VinyltunePlaybackService.instance
            if (service != null) {
                isPlaying = service.exoPlayer.isPlaying
                currentPositionMs = service.exoPlayer.currentPosition
                durationMs = service.exoPlayer.duration.coerceAtLeast(0L)
                service.onTrackChangedListener = { mediaItem ->
                    val trackId = mediaItem.mediaId
                    val foundSong = songs.find { it.songId == trackId }
                        ?: SongEntity(
                            songId = trackId,
                            title = mediaItem.mediaMetadata.title?.toString() ?: "Vinyltune Track",
                            artistName = mediaItem.mediaMetadata.artist?.toString() ?: "Unknown Artist",
                            coverUrl = mediaItem.mediaMetadata.artworkUri?.toString(),
                            durationMs = 0L
                        )
                    currentSong = foundSong
                    isMiniPlayerDismissed = false
                }
            }
            delay(400)
        }
    }

    // Queue Playback Action with ExoPlayer ResolvingDataSource & Continuous Next/Auto-Mix
    val playQueue: (List<SongEntity>, Int) -> Unit = { queueToPlay, startIndex ->
        if (queueToPlay.isNotEmpty()) {
            val safeIndex = startIndex.coerceIn(0, queueToPlay.size - 1)
            val selectedSong = queueToPlay[safeIndex]
            currentSong = selectedSong
            isMiniPlayerDismissed = false
            coroutineScope.launch {
                var service = VinyltunePlaybackService.instance
                if (service == null) {
                    try {
                        val svcIntent = android.content.Intent(context, VinyltunePlaybackService::class.java)
                        context.startService(svcIntent)
                    } catch (_: Exception) {}
                    for (i in 0 until 15) {
                        delay(100)
                        service = VinyltunePlaybackService.instance
                        if (service != null) break
                    }
                }
                if (service != null) {
                    try {
                        service.playSongList(queueToPlay, safeIndex)
                        isPlaying = true
                    } catch (e: Exception) {
                        timber.log.Timber.e(e, "Error starting song list playback")
                    }
                }
                try {
                    database.songDao().recordPlayEvent(selectedSong.songId, 1000L, System.currentTimeMillis())
                } catch (_: Exception) {}
            }
        }
        Unit
    }

    // Single Track Playback Action (routes through queue if in library, or creates single-item queue)
    val playTrack: (SongEntity) -> Unit = { songToPlay: SongEntity ->
        val foundIndex = songs.indexOfFirst { it.songId == songToPlay.songId }
        if (foundIndex != -1) {
            playQueue(songs, foundIndex)
        } else {
            playQueue(listOf(songToPlay), 0)
        }
    }

    val togglePlayPause: () -> Unit = {
        val service = VinyltunePlaybackService.instance
        if (service != null) {
            if (service.exoPlayer.isPlaying) {
                service.exoPlayer.pause()
                isPlaying = false
            } else {
                service.exoPlayer.play()
                isPlaying = true
            }
        } else if (currentSong != null) {
            playTrack(currentSong!!)
        }
        Unit
    }

    val toggleFavorite: () -> Unit = {
        currentSong?.let { song ->
            val newLiked = !song.isLiked
            currentSong = song.copy(isLiked = newLiked)
            songs = songs.map { if (it.songId == song.songId) it.copy(isLiked = newLiked) else it }
            coroutineScope.launch {
                database.songDao().updateLikedStatus(song.songId, newLiked)
                likedSongs = database.songDao().getLikedSongs()
            }
        }
        Unit
    }

    val skipNext = {
        val service = VinyltunePlaybackService.instance
        if (service != null && service.exoPlayer.mediaItemCount > 0 && service.exoPlayer.hasNextMediaItem()) {
            service.exoPlayer.seekToNextMediaItem()
        } else if (songs.isNotEmpty()) {
            val currentIndex = songs.indexOfFirst { it.songId == currentSong?.songId }
            val nextIndex = if (currentIndex in 0 until songs.size - 1) currentIndex + 1 else 0
            playQueue(songs, nextIndex)
        }
    }

    val skipPrevious = {
        val service = VinyltunePlaybackService.instance
        if (service != null && service.exoPlayer.mediaItemCount > 0 && service.exoPlayer.hasPreviousMediaItem()) {
            service.exoPlayer.seekToPreviousMediaItem()
        } else if (songs.isNotEmpty()) {
            val currentIndex = songs.indexOfFirst { it.songId == currentSong?.songId }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else songs.size - 1
            playQueue(songs, prevIndex)
        }
    }

    // Redirect away from Replay/Stats if disabled in Appearance Studio › Features
    LaunchedEffect(appearance.enableStatsDashboard, currentTab) {
        if (!appearance.enableStatsDashboard && currentTab == AppTab.STATS) {
            currentTab = AppTab.HOME
        }
    }

    // Sync runtime feature & widget theme flags to shared prefs so services/widgets/AOD stay aligned
    LaunchedEffect(appearance) {
        runCatching {
            val prefs = context.getSharedPreferences("vinyltune_runtime_prefs", android.content.Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean("aod_enabled", appearance.aodEnabled)
                .putBoolean("aod_auto_start_screen_off", appearance.aodAutoStartScreenOff)
                .putBoolean("ios_held_context_menus", appearance.iosHeldContextMenus)
                .putBoolean("sync_glance_widget_theme", appearance.syncGlanceWidgetTheme)
                .putBoolean("enable_automix", appearance.enableAutomix)
                .putBoolean("enable_crossfade", appearance.enableCrossfade)
                .putBoolean("enable_equalizer", appearance.enableEqualizer)
                .putBoolean("enable_discord_rpc", appearance.enableDiscordRpc)
                .putBoolean("enable_google_cast", appearance.enableGoogleCast)
                .putBoolean("enable_fcast", appearance.enableFCast)
                .putBoolean("enable_dlna", appearance.enableDlna)
                .putBoolean("enable_ai_translation", appearance.enableAiTranslation)
                .putBoolean("enable_listen_together", appearance.enableListenTogether)
                .putBoolean("enable_spotify", appearance.enableSpotifyIntegration)
                .putBoolean("enable_music_recognition", appearance.enableMusicRecognition)
                .putBoolean("lyrics_auto_translate", appearance.lyricsAutoTranslate)
                .putBoolean("lyrics_auto_romanize", appearance.lyricsAutoRomanize)
                .putString("enabled_lyrics_providers", appearance.enabledLyricsProviders.joinToString(","))
                .putString("widget_theme_mode", appearance.themeMode.name)
                .putString("widget_accent", appearance.accentPalette.name)
                .apply()
        }
    }

    val progressFraction = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    VinyltuneTheme(appearance = appearance, dynamicColor = dynamicTrackColor) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isEdgeToEdgeHome =
                !showSettings && !showDownloadsScreen && selectedPlaylistForDetail == null && currentTab == AppTab.HOME
            Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!isPlayerExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                            ) {
                                // 1. Sliding Floating Miniplayer (Modern Glass vs Spinning Vinyl Disc)
                                if (currentSong != null && !isMiniPlayerDismissed) {
                                    AnimatedContent(
                                        targetState = experience.miniPlayerStyle,
                                        label = "miniPlayerStyle",
                                    ) { miniStyle ->
                                        if (miniStyle == SurfaceStyle.VINYL) {
                                            VinylMiniPlayer(
                                                title = currentSong?.title.orEmpty(),
                                                artist = currentSong?.artistName.orEmpty(),
                                                isPlaying = isPlaying,
                                                progress = progressFraction,
                                                palette = vinylPalette,
                                                onOpenPlayer = { isPlayerExpanded = true },
                                                onTogglePlay = togglePlayPause,
                                                onNext = skipNext,
                                            )
                                        } else {
                                            MiniPlayer(
                                                currentSong = currentSong,
                                                isPlaying = isPlaying,
                                                progressFraction = progressFraction,
                                                onPlayPause = togglePlayPause,
                                                onSkipNext = skipNext,
                                                onSkipPrevious = skipPrevious,
                                                onToggleFavorite = toggleFavorite,
                                                onExpandPlayer = { isPlayerExpanded = true },
                                                onDismiss = {
                                                    isMiniPlayerDismissed = true
                                                    val service = VinyltunePlaybackService.instance
                                                    service?.exoPlayer?.stop()
                                                    service?.exoPlayer?.clearMediaItems()
                                                    isPlaying = false
                                                    currentSong = null
                                                }
                                            )
                                        }
                                    }
                                }

                                // 2. Floating Navigation Toolbar with Tabs (Hidden on Settings & Downloads)
                                if (!showSettings && !showDownloadsScreen && selectedPlaylistForDetail == null) {
                                    FloatingNavigationToolbar(
                                        currentTab = currentTab,
                                        onTabSelected = { tab ->
                                            currentTab = tab
                                            showSettings = false
                                            showDownloadsScreen = false
                                            selectedPlaylistForDetail = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                ) { paddingValues ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .then(if (isEdgeToEdgeHome) Modifier else Modifier.statusBarsPadding())
                    ) {
                        when {
                            showSettings -> {
                                SettingsScreen(
                                    currentAppearance = appearance,
                                    onAppearanceChanged = { newAppearance ->
                                        appearance = newAppearance
                                        ThemeRepository.saveAppearance(context, newAppearance)
                                    },
                                    totalPlayTimeMs = totalPlayTimeMs,
                                    totalPlays = totalPlays,
                                    topArtists = topArtists,
                                    topSongs = songs.sortedByDescending { it.playCount },
                                    onSongSelected = playTrack,
                                    onOpenAccountSync = { showAccountSync = true },
                                    onBackupRestored = reloadLibraryData,
                                    onBack = { showSettings = false }
                                )
                            }
                            showDownloadsScreen -> {
                                androidx.activity.compose.BackHandler { showDownloadsScreen = false }
                                DownloadsScreen(
                                    downloadManager = downloadManager,
                                    downloads = downloads,
                                    onPlayTrack = { title, artist, _ ->
                                        val match = songs.find {
                                            it.title.equals(title, true) && it.artistName.equals(artist, true)
                                        } ?: songs.find { it.title.equals(title, true) }
                                        if (match != null) {
                                            playTrack(match)
                                        } else {
                                            downloads.find {
                                                it.title.equals(title, true) && it.artistName.equals(artist, true)
                                            }?.let { dl ->
                                                playTrack(
                                                    SongEntity(
                                                        songId = dl.songId,
                                                        title = dl.title,
                                                        artistId = null,
                                                        artistName = dl.artistName,
                                                        albumTitle = dl.albumTitle,
                                                        coverUrl = dl.coverUrl,
                                                        audioUrl = dl.audioUrl,
                                                        localFilePath = dl.localFilePath,
                                                    )
                                                )
                                            }
                                        }
                                    },
                                    onBack = { showDownloadsScreen = false }
                                )
                            }
                            selectedPlaylistForDetail != null -> {
                                androidx.activity.compose.BackHandler { selectedPlaylistForDetail = null }
                                PlaylistDetailView(
                                    playlist = selectedPlaylistForDetail!!,
                                    database = database,
                                    onSongSelected = playTrack,
                                    onPlayQueue = playQueue,
                                    onBack = { selectedPlaylistForDetail = null }
                                )
                            }
                            else -> {
                                when (currentTab) {
                                    AppTab.HOME -> {
                                        HomeScreen(
                                            songs = songs,
                                            playlists = playlists,
                                            activeAccount = activeAccount,
                                            isLoading = isLoadingHome,
                                            onSongSelected = playTrack,
                                            onPlayQueue = playQueue,
                                            onPlaylistSelected = { pl ->
                                                selectedPlaylistForDetail = pl
                                            },
                                            onOpenSearch = { currentTab = AppTab.SEARCH },
                                            onOpenAccountSync = { showAccountSync = true },
                                            onOpenSettings = { showSettings = true },
                                            activeIcon = activeIcon,
                                            onOpenIconPack = { showIconPackSheet = true },
                                            currentSong = currentSong,
                                            isPlaying = isPlaying,
                                            onTogglePlayPause = togglePlayPause
                                        )
                                    }
                                    AppTab.EXPLORE -> {
                                        ExploreScreen(
                                            songs = songs,
                                            activeAccount = activeAccount,
                                            onSongSelected = playTrack,
                                            onPlayQueue = playQueue
                                        )
                                    }
                                    AppTab.LIBRARY -> {
                                        if (experience.homeAndLibraryStyle == SurfaceStyle.VINYL) {
                                            val crateSongs = remember(songs) {
                                                songs.map { entity ->
                                                    Song(
                                                        videoId = entity.songId,
                                                        title = entity.title,
                                                        artist = entity.artistName,
                                                        thumbnailUrl = entity.coverUrl,
                                                        albumName = entity.albumTitle,
                                                    )
                                                }
                                            }
                                            CrateDiggingView(
                                                songs = crateSongs,
                                                onPlaySong = { selected ->
                                                    val match = songs.find { it.songId == selected.videoId }
                                                    if (match != null) {
                                                        playTrack(match)
                                                    }
                                                },
                                                onOpenStudio = { showVinylStudio = true },
                                            )
                                        } else {
                                            LibraryScreen(
                                                playlists = playlists,
                                                likedSongs = likedSongs,
                                                downloadCount = downloads.size,
                                                onOpenDownloads = { showDownloadsScreen = true },
                                                onSongSelected = playTrack,
                                                onPlayQueue = playQueue,
                                                onCreatePlaylist = { name, desc ->
                                                    coroutineScope.launch {
                                                        val newPl = PlaylistEntity(
                                                            playlistId = "pl_${System.currentTimeMillis()}",
                                                            name = name,
                                                            description = desc
                                                        )
                                                        database.playlistDao().upsertPlaylist(newPl)
                                                        playlists = database.playlistDao().getPlaylists()
                                                    }
                                                },
                                                onScanLocalFiles = {
                                                    coroutineScope.launch {
                                                        val scanner = com.theneotic.vinyltune.data.local.scanner.LocalSongScanner(context, database)
                                                        scanner.scanLocalMedia()
                                                        songs = database.songDao().getLibrarySongs()
                                                    }
                                                    Unit
                                                }
                                            )
                                        }
                                    }
                                    AppTab.SEARCH -> {
                                        com.theneotic.vinyltune.ui.explore.VinyltuneSearchTab(
                                            localSongs = songs,
                                            activeAccount = activeAccount,
                                            currentSong = currentSong,
                                            isPlaying = isPlaying,
                                            onSongSelected = playTrack,
                                            onPlayQueue = playQueue
                                        )
                                    }
                                    AppTab.STATS -> {
                                        StatsScreen(
                                            totalPlayTimeMs = totalPlayTimeMs,
                                            totalPlays = totalPlays,
                                            topArtists = topArtists,
                                            topSongs = songs,
                                            onSongSelected = playTrack,
                                            onOpenAccountSync = { showAccountSync = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Immersive Full-Screen Player (or Landscape Dual-Deck DJ Mode)
                AnimatedVisibility(
                    visible = isPlayerExpanded,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    if (isLandscape && experience.enableLandscapeDualDeck) {
                        val currentIndex = songs.indexOfFirst { it.songId == currentSong?.songId }
                        val nextSong = if (songs.isNotEmpty() && currentIndex >= 0) {
                            songs[(currentIndex + 1) % songs.size]
                        } else {
                            songs.firstOrNull()
                        }
                        DualDeckDjScreen(
                            deckATitle = currentSong?.title ?: "Ready to Spin",
                            deckAArtist = currentSong?.artistName ?: "Vinyltune",
                            deckBTitle = nextSong?.title ?: "Up Next",
                            deckBArtist = nextSong?.artistName ?: "Queue Deck B",
                            isPlaying = isPlaying,
                            progress = progressFraction,
                            onTogglePlay = togglePlayPause,
                            onCrossfadeChanged = { _ -> Unit },
                            onNextTrack = skipNext,
                            onClose = { isPlayerExpanded = false },
                        )
                    } else {
                        PlayerScreen(
                            song = currentSong,
                            isPlaying = isPlaying,
                            currentPositionMs = currentPositionMs,
                            durationMs = durationMs,
                            lyrics = lyrics,
                            queue = songs,
                            isAutoMixEnabled = isAutoMixEnabled,
                            onToggleAutoMix = {
                                isAutoMixEnabled = !isAutoMixEnabled
                                VinyltunePlaybackService.instance?.isAutoMixEnabled = isAutoMixEnabled
                            },
                            onSelectTrack = playTrack,
                            onPlayPause = togglePlayPause,
                            onSeekTo = { targetMs ->
                                val service = VinyltunePlaybackService.instance
                                service?.exoPlayer?.seekTo(targetMs)
                                currentPositionMs = targetMs
                            },
                            onSkipNext = skipNext,
                            onSkipPrevious = skipPrevious,
                            onToggleFavorite = toggleFavorite,
                            onDownloadOffline = {
                                currentSong?.let { s ->
                                    downloadManager.startDownload(
                                        songId = s.songId,
                                        audioUrl = s.audioUrl.orEmpty(),
                                        title = s.title,
                                        artistName = s.artistName,
                                        albumTitle = s.albumTitle,
                                        coverUrl = s.coverUrl
                                    )
                                }
                            },
                            onDismiss = { isPlayerExpanded = false },
                            onLyricsUpdated = { newLyrics -> lyrics = newLyrics }
                        )
                    }
                }

                // 4. Cloud Sync / YouTube Account Login Dialog
                if (showAccountSync) {
                    YouTubeLoginDialog(
                        activeAccount = activeAccount,
                        syncManager = syncManager,
                        onDismiss = { showAccountSync = false },
                        onAccountUpdated = {
                            coroutineScope.launch {
                                activeAccount = database.youtubeAccountDao().getActiveAccount()
                                songs = database.songDao().getLibrarySongs()
                                likedSongs = database.songDao().getLikedSongs()
                            }
                            Unit
                        }
                    )
                }

                // 5. App Icon & Icon Pack Customization Sheet
                if (showIconPackSheet) {
                    IconPackSheet(
                        onDismiss = { showIconPackSheet = false }
                    )
                }

                // 5b. Global Vinyl Studio Customization Sheet
                if (showVinylStudio) {
                    VinylCustomizationSheet(
                        palette = vinylPalette,
                        title = currentSong?.title ?: "Vinyltune",
                        artist = currentSong?.artistName ?: "Studio",
                        artworkBitmap = currentCoverBitmap,
                        onDismiss = { showVinylStudio = false },
                    )
                }

                // 5c. In-App Update Available Dialog (global reactive state)
                val availableUpdate by com.theneotic.vinyltune.data.remote.updates.UpdateChecker.available.collectAsState()
                var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) {
                    runCatching { com.theneotic.vinyltune.data.remote.updates.UpdateChecker.check() }
                }
                val activeUpdate = availableUpdate
                if (activeUpdate != null && activeUpdate.version != dismissedUpdateVersion) {
                    com.theneotic.vinyltune.ui.components.UpdateAvailableDialog(
                        version = activeUpdate.version,
                        notes = activeUpdate.notes,
                        hasApkAsset = !activeUpdate.apkUrl.isNullOrBlank(),
                        isPrerelease = activeUpdate.isPrerelease,
                        onDismiss = { dismissedUpdateVersion = activeUpdate.version },
                        onDownload = {
                            com.theneotic.vinyltune.data.remote.updates.UpdateChecker.startDownload(context)
                        },
                        onCancelDownload = {
                            com.theneotic.vinyltune.data.remote.updates.UpdateChecker.cancelDownload()
                        },
                        onInstall = {
                            val ready = com.theneotic.vinyltune.data.remote.updates.UpdateChecker.download.value
                            if (ready is com.theneotic.vinyltune.data.remote.updates.UpdateDownloadState.Ready) {
                                com.theneotic.vinyltune.data.remote.updates.UpdateChecker.installApk(context, ready.file)
                            }
                        },
                        onOpenReleasePage = {
                            val url = activeUpdate.releaseUrl.ifBlank { "https://github.com/theneotic/vinyltune-app/releases/latest" }
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                    )
                }

                // 6. Smooth Cinematic Splash Intro Overlay
                AnimatedVisibility(
                    visible = showSplash,
                    enter = fadeIn(),
                    exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(durationMillis = 350))
                ) {
                    SplashIntroScreen(
                        activeIcon = activeIcon,
                        onAnimationFinished = {
                            showSplash = false
                        }
                    )
                }
            }
        }
    }
