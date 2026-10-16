package com.theneotic.vinylogue.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.theneotic.vinylogue.core.database.VinylogueDatabase
import com.theneotic.vinylogue.core.database.dao.ArtistStatResult
import com.theneotic.vinylogue.core.database.entity.DownloadEntity
import com.theneotic.vinylogue.core.database.entity.MusicRecognitionEntity
import com.theneotic.vinylogue.core.database.entity.PlaylistEntity
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinylogue.core.download.VinylogueDownloadManager
import com.theneotic.vinylogue.core.recognition.AcousticMusicRecognitionEngine
import com.theneotic.vinylogue.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinylogue.data.remote.lyrics.LyricsLine
import com.theneotic.vinylogue.service.VinyloguePlaybackService
import com.theneotic.vinylogue.ui.auth.YouTubeLoginDialog
import com.theneotic.vinylogue.ui.downloads.DownloadsScreen
import com.theneotic.vinylogue.ui.explore.ExploreScreen
import com.theneotic.vinylogue.ui.home.HomeScreen
import com.theneotic.vinylogue.ui.library.LibraryScreen
import com.theneotic.vinylogue.ui.miniplayer.MiniPlayer
import com.theneotic.vinylogue.ui.navigation.AppTab
import com.theneotic.vinylogue.ui.navigation.FloatingNavigationToolbar
import com.theneotic.vinylogue.ui.player.PlayerScreen
import com.theneotic.vinylogue.ui.recognition.MusicRecognitionScreen
import com.theneotic.vinylogue.ui.settings.SettingsScreen
import com.theneotic.vinylogue.ui.splash.SplashIntroScreen
import com.theneotic.vinylogue.ui.stats.StatsScreen
import com.theneotic.vinylogue.ui.theme.PureBlack
import com.theneotic.vinylogue.ui.theme.VinylogueAppearance
import com.theneotic.vinylogue.ui.theme.VinylogueTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun VinylogueApp(
    database: VinylogueDatabase,
    downloadManager: VinylogueDownloadManager,
    syncManager: YouTubeSyncManager,
    recognitionEngine: AcousticMusicRecognitionEngine
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // State: Theme & Appearance
    var appearance by remember { mutableStateOf(VinylogueAppearance()) }

    // State: Splash Intro
    var showSplash by remember { mutableStateOf(true) }

    // State: Navigation & Modals
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showAccountSync by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDownloadsScreen by remember { mutableStateOf(false) }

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

    // Playback Polling ticker
    LaunchedEffect(isPlaying) {
        while (true) {
            val service = VinyloguePlaybackService.instance
            if (service != null) {
                isPlaying = service.exoPlayer.isPlaying
                currentPositionMs = service.exoPlayer.currentPosition
                durationMs = service.exoPlayer.duration.coerceAtLeast(0L)
            }
            delay(400)
        }
    }

    // Actions
    val playTrack: (SongEntity) -> Unit = { songToPlay: SongEntity ->
        currentSong = songToPlay
        val service = VinyloguePlaybackService.instance
        if (service != null) {
            val audioUrl = songToPlay.audioUrl ?: songToPlay.localFilePath ?: ""
            if (audioUrl.isNotBlank()) {
                val mediaItem = androidx.media3.common.MediaItem.fromUri(audioUrl)
                service.exoPlayer.setMediaItem(mediaItem)
                service.exoPlayer.prepare()
                service.exoPlayer.play()
                isPlaying = true
            }
        }
        coroutineScope.launch {
            database.songDao().recordPlayEvent(songToPlay.songId, 1000L, System.currentTimeMillis())
        }
        Unit
    }

    val togglePlayPause: () -> Unit = {
        val service = VinyloguePlaybackService.instance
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
            coroutineScope.launch {
                database.songDao().updateLikedStatus(song.songId, newLiked)
                likedSongs = database.songDao().getLikedSongs()
            }
        }
        Unit
    }

    val skipNext = {
        if (songs.isNotEmpty()) {
            val currentIndex = songs.indexOfFirst { it.songId == currentSong?.songId }
            val nextIndex = if (currentIndex in 0 until songs.size - 1) currentIndex + 1 else 0
            playTrack(songs[nextIndex])
        }
    }

    val skipPrevious = {
        if (songs.isNotEmpty()) {
            val currentIndex = songs.indexOfFirst { it.songId == currentSong?.songId }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else songs.size - 1
            playTrack(songs[prevIndex])
        }
    }

    val progressFraction = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    VinylogueTheme(appearance = appearance) {
        if (showSplash) {
            SplashIntroScreen(
                onAnimationFinished = {
                    showSplash = false
                }
            )
        } else {
            Scaffold(
                containerColor = PureBlack,
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        // 1. Sliding Floating Miniplayer
                        if (currentSong != null && !isPlayerExpanded) {
                            MiniPlayer(
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                progressFraction = progressFraction,
                                onPlayPause = togglePlayPause,
                                onSkipNext = skipNext,
                                onSkipPrevious = skipPrevious,
                                onToggleFavorite = toggleFavorite,
                                onExpandPlayer = { isPlayerExpanded = true }
                            )
                        }

                        // 2. Floating Navigation Toolbar with Tabs
                        FloatingNavigationToolbar(
                            currentTab = currentTab,
                            onTabSelected = { tab ->
                                currentTab = tab
                                showSettings = false
                                showDownloadsScreen = false
                            }
                        )
                    }
                }
            ) { paddingValues ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    when {
                        showSettings -> {
                            SettingsScreen(
                                currentAppearance = appearance,
                                onAppearanceChanged = { appearance = it },
                                onOpenAccountSync = { showAccountSync = true },
                                onBack = { showSettings = false }
                            )
                        }
                        showDownloadsScreen -> {
                            DownloadsScreen(
                                downloadManager = downloadManager,
                                downloads = downloads,
                                onPlayTrack = { title, artist, cover ->
                                    val match = songs.find { it.title.equals(title, true) }
                                    if (match != null) playTrack(match)
                                },
                                onBack = { showDownloadsScreen = false }
                            )
                        }
                        else -> {
                            when (currentTab) {
                                AppTab.HOME -> {
                                    HomeScreen(
                                        songs = songs,
                                        activeAccount = activeAccount,
                                        isLoading = isLoadingHome,
                                        onSongSelected = playTrack,
                                        onOpenSearch = { currentTab = AppTab.EXPLORE },
                                        onOpenAccountSync = { showAccountSync = true },
                                        onOpenSettings = { showSettings = true }
                                    )
                                }
                                AppTab.EXPLORE -> {
                                    ExploreScreen(
                                        songs = songs,
                                        onSongSelected = playTrack
                                    )
                                }
                                AppTab.RECOGNITION -> {
                                    MusicRecognitionScreen(
                                        recognitionEngine = recognitionEngine,
                                        recentRecognitions = recentRecognitions,
                                        onPlayTrack = { title, artist, cover ->
                                            val found = songs.find { it.title.equals(title, true) }
                                            if (found != null) {
                                                playTrack(found)
                                            } else {
                                                val dummy = SongEntity(
                                                    songId = "rec_${System.currentTimeMillis()}",
                                                    title = title,
                                                    artistId = null,
                                                    artistName = artist,
                                                    coverUrl = cover
                                                )
                                                playTrack(dummy)
                                            }
                                        },
                                        onAddToPlaylist = { /* add to playlist */ }
                                    )
                                }
                                AppTab.LIBRARY -> {
                                    LibraryScreen(
                                        playlists = playlists,
                                        likedSongs = likedSongs,
                                        downloadCount = downloads.size,
                                        onOpenDownloads = { showDownloadsScreen = true },
                                        onSongSelected = playTrack,
                                        onCreatePlaylist = { name, desc ->
                                            coroutineScope.launch {
                                                val newEntity = PlaylistEntity(
                                                    playlistId = "pl_${System.currentTimeMillis()}",
                                                    name = name,
                                                    description = desc
                                                )
                                                database.playlistDao().upsertPlaylist(newEntity)
                                            }
                                            Unit
                                        },
                                        onScanLocalFiles = {
                                            coroutineScope.launch {
                                                val scanner = com.theneotic.vinylogue.data.local.scanner.LocalSongScanner(context, database)
                                                scanner.scanLocalMedia()
                                                songs = database.songDao().getLibrarySongs()
                                            }
                                            Unit
                                        }
                                    )
                                }
                                AppTab.STATS -> {
                                    StatsScreen(
                                        totalPlayTimeMs = totalPlayTimeMs,
                                        totalPlays = totalPlays,
                                        topArtists = topArtists,
                                        topSongs = songs.sortedByDescending { it.playCount },
                                        onSongSelected = playTrack,
                                        onOpenAccountSync = { showAccountSync = true },
                                        onShuffleTopSongs = { topList ->
                                            if (topList.isNotEmpty()) {
                                                val shuffled = topList.shuffled()
                                                playTrack(shuffled.first())
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Immersive Full-Screen Player Modal
                if (isPlayerExpanded) {
                    PlayerScreen(
                        song = currentSong,
                        isPlaying = isPlaying,
                        currentPositionMs = currentPositionMs,
                        durationMs = durationMs,
                        lyrics = lyrics,
                        queue = songs,
                        isAutoMixEnabled = isAutoMixEnabled,
                        onToggleAutoMix = { isAutoMixEnabled = !isAutoMixEnabled },
                        onSelectTrack = playTrack,
                        onPlayPause = togglePlayPause,
                        onSeekTo = { targetMs ->
                            val service = VinyloguePlaybackService.instance
                            service?.exoPlayer?.seekTo(targetMs)
                            currentPositionMs = targetMs
                        },
                        onSkipNext = skipNext,
                        onSkipPrevious = skipPrevious,
                        onToggleFavorite = toggleFavorite,
                        onDownloadOffline = {
                            currentSong?.let { s ->
                                val url = s.audioUrl ?: ""
                                if (url.isNotBlank()) {
                                    downloadManager.startDownload(
                                        songId = s.songId,
                                        audioUrl = url,
                                        title = s.title,
                                        artistName = s.artistName,
                                        coverUrl = s.coverUrl
                                    )
                                }
                            }
                        },
                        onDismiss = { isPlayerExpanded = false }
                    )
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
            }
        }
    }
}
