package com.theneotic.vinyltune.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.remote.auth.AppleMusicAuthManager
import com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager
import com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinyltune.data.remote.online.PlaylistImportEngine
import com.theneotic.vinyltune.ui.home.ScallopMorphShape
import com.theneotic.vinyltune.ui.theme.LibraryDefaultView
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private enum class LibrarySortMode(val label: String) {
    DEFAULT("Pinned"),
    TITLE_ASC("A–Z"),
    TITLE_DESC("Z–A"),
}

private val LibraryCookieShape = ScallopMorphShape(progress = 1f, lobes = 9, depth = 0.085f)
private val LibraryCardExtraLarge = RoundedCornerShape(26.dp)
private val LibraryCardLarge = RoundedCornerShape(16.dp)

/**
 * Merged BitChord × ArchiveTune Library screen:
 * - ArchiveTune: Ambient tonal radial glow, Bento Quick Access auto-playlists (tall Liked hero +
 *   Downloads + Top Played), morphing pill tabs, Cookie9Sided artist avatars, connected List/Grid toggle.
 * - BitChord: Hairline folder link list (Downloads, Local Music, Liked, Spotify), live-reactive
 *   pinned playlists (`pinnedFirst`), LibrarySort (Pinned / A–Z / Z–A override), contextual
 *   New/Import playlist cards, capped shelf previews, and duplicate-safe Lazy keys.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    playlists: List<PlaylistEntity>,
    likedSongs: List<SongEntity>,
    downloadCount: Int,
    onOpenDownloads: () -> Unit,
    onSongSelected: (SongEntity) -> Unit,
    onPlayQueue: ((List<SongEntity>, Int) -> Unit)? = null,
    onCreatePlaylist: (String, String) -> Unit,
    onScanLocalFiles: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appearance = LocalAppearance.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val db = remember { VinyltuneDatabase.getInstance(context) }

    var activePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf("All") }
    var sortMode by remember { mutableStateOf(LibrarySortMode.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var pinnedIds by remember {
        mutableStateOf(playlists.filter { it.isPinned }.map { it.playlistId }.toSet())
    }
    var hiddenIds by remember { mutableStateOf(setOf<String>()) }
    var actionFeedbackText by remember { mutableStateOf<String?>(null) }

    val pinchState = remember(appearance.libraryGridColumns) { LibraryGridPinch(appearance.libraryGridColumns) }
    var gridColumns by remember(appearance.libraryGridColumns) {
        mutableIntStateOf(appearance.libraryGridColumns.coerceIn(LibraryGridColumnsRange))
    }
    var activeViewMode by remember(appearance.libraryDefaultView) { mutableStateOf(appearance.libraryDefaultView) }
    val artRadius = appearance.artworkShape.radius.coerceAtMost(20.dp)

    LaunchedEffect(playlists) {
        pinnedIds = playlists.filter { it.isPinned }.map { it.playlistId }.toSet()
    }

    if (activePlaylist != null) {
        BackHandler { activePlaylist = null }
        PlaylistDetailView(
            playlist = activePlaylist!!,
            database = db,
            onSongSelected = onSongSelected,
            onPlayQueue = onPlayQueue,
            onBack = { activePlaylist = null },
            modifier = modifier,
        )
        return
    }

    val spotifyAuth = remember { SpotifyAuthManager(context) }
    var spotifyLoggedIn by remember { mutableStateOf(spotifyAuth.isLoggedIn()) }
    var spotifyPlaylists by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var isLoadingSpotify by remember { mutableStateOf(false) }
    var spotifyError by remember { mutableStateOf<String?>(null) }

    val appleAuth = remember { AppleMusicAuthManager(context) }
    var appleLoggedIn by remember { mutableStateOf(appleAuth.isLoggedIn()) }
    var applePlaylists by remember {
        mutableStateOf<List<JSONObject>>(
            runCatching {
                val cached = appleAuth.getCachedPlaylists()
                (0 until cached.length()).map { cached.getJSONObject(it) }
            }.getOrDefault(emptyList())
        )
    }
    var isLoadingApple by remember { mutableStateOf(false) }
    var appleError by remember { mutableStateOf<String?>(null) }

    val importEngine = remember { PlaylistImportEngine(appleAuth, spotifyAuth, db) }
    var showImportSheet by remember { mutableStateOf(false) }

    val ytSyncManager = remember { YouTubeSyncManager(context, db) }
    var ytConnected by remember { mutableStateOf(false) }
    var isSyncingYouTube by remember { mutableStateOf(false) }
    var youtubeError by remember { mutableStateOf<String?>(null) }

    var totalLibraryTracks by remember { mutableIntStateOf(likedSongs.size) }
    var totalListeningTimeMs by remember { mutableStateOf(0L) }

    LaunchedEffect(playlists.size, likedSongs.size, downloadCount) {
        withContext(Dispatchers.IO) {
            val libCount = runCatching { db.songDao().getLibrarySongs().size }.getOrDefault(likedSongs.size)
            val playMs = runCatching { db.statsDao().getTotalPlayTimeMs() ?: 0L }.getOrDefault(0L)
            val hasYt = runCatching { db.youtubeAccountDao().getActiveAccount() != null }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                totalLibraryTracks = maxOf(libCount, likedSongs.size)
                totalListeningTimeMs = playMs
                ytConnected = hasYt
            }
        }
    }

    fun loadSpotifyPlaylists() {
        val loggedIn = spotifyAuth.isLoggedIn()
        spotifyLoggedIn = loggedIn
        if (!loggedIn) {
            spotifyError = null
            return
        }
        isLoadingSpotify = true
        spotifyError = null
        scope.launch(Dispatchers.IO) {
            var caughtError: String? = null
            val loaded = runCatching {
                val arr = spotifyAuth.fetchSpotifyPlaylists()
                (0 until arr.length()).map { arr.getJSONObject(it) }
            }.onFailure { err ->
                caughtError = err.message ?: err.javaClass.simpleName
            }.getOrDefault(emptyList())
            val resolvedError = if (loaded.isEmpty()) {
                caughtError ?: spotifyAuth.lastError
            } else {
                null
            }
            withContext(Dispatchers.Main) {
                spotifyPlaylists = loaded
                spotifyLoggedIn = spotifyAuth.isLoggedIn()
                spotifyError = resolvedError
                isLoadingSpotify = false
            }
        }
    }

    fun syncYouTubeLibrary() {
        if (isSyncingYouTube) return
        isSyncingYouTube = true
        youtubeError = null
        actionFeedbackText = "Syncing YouTube Music library…"
        scope.launch(Dispatchers.IO) {
            val account = runCatching { db.youtubeAccountDao().getActiveAccount() }.getOrNull()
            val cookies = account?.cookie.orEmpty()
            if (account == null || cookies.isBlank()) {
                withContext(Dispatchers.Main) {
                    isSyncingYouTube = false
                    ytConnected = false
                    val msg = "YouTube Music not connected — sign in via Settings › Account"
                    youtubeError = msg
                    actionFeedbackText = msg
                }
                return@launch
            }
            val res = ytSyncManager.syncLibrary(
                cookies = cookies,
                visitorData = account.visitorData,
                dataSyncId = account.dataSyncId,
            )
            withContext(Dispatchers.Main) {
                isSyncingYouTube = false
                res.onSuccess { summary ->
                    val warnSuffix = if (summary.warnings.isNotEmpty()) " (${summary.warnings.joinToString("; ")})" else ""
                    youtubeError = summary.warnings.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                    actionFeedbackText = "Synced ${summary.likedSongsSynced} likes & ${summary.playlistsSynced} playlists$warnSuffix"
                }.onFailure { err ->
                    val msg = err.message ?: ytSyncManager.lastError ?: "YouTube sync failed"
                    youtubeError = msg
                    actionFeedbackText = "YouTube sync failed: $msg"
                }
            }
        }
    }

    fun loadApplePlaylists() {
        val loggedIn = appleAuth.isLoggedIn()
        appleLoggedIn = loggedIn
        if (!loggedIn) {
            appleError = null
            return
        }
        isLoadingApple = true
        appleError = null
        scope.launch(Dispatchers.IO) {
            var caughtError: String? = null
            val loaded = runCatching {
                val arr = appleAuth.fetchLibraryPlaylists()
                (0 until arr.length()).map { arr.getJSONObject(it) }
            }.onFailure { err ->
                caughtError = err.message ?: err.javaClass.simpleName
            }.getOrDefault(emptyList())
            val resolvedError = if (loaded.isEmpty()) {
                caughtError ?: appleAuth.lastError
            } else null
            withContext(Dispatchers.Main) {
                applePlaylists = loaded
                appleLoggedIn = appleAuth.isLoggedIn()
                appleError = resolvedError
                isLoadingApple = false
            }
        }
    }

    LaunchedEffect(appearance.enableSpotifyIntegration, selectedFilter) {
        if (appearance.enableSpotifyIntegration && selectedFilter == "Spotify" && spotifyPlaylists.isEmpty()) {
            loadSpotifyPlaylists()
        }
        if (selectedFilter == "Apple Music" && applePlaylists.isEmpty()) {
            loadApplePlaylists()
        }
    }

    val filters = remember(appearance.enableSpotifyIntegration) {
        buildList {
            add("All")
            add("Playlists")
            add("Apple Music")
            if (appearance.enableSpotifyIntegration) add("Spotify")
            add("Liked Songs")
            add("Offline")
            add("Artists")
        }
    }

    // BitChord pinnedFirst + LibrarySort override
    val displayedPlaylists = remember(playlists, pinnedIds, hiddenIds, sortMode) {
        val visible = playlists.distinctBy { it.playlistId }.filterNot { it.playlistId in hiddenIds }
        when (sortMode) {
            LibrarySortMode.DEFAULT -> visible.sortedWith(
                compareByDescending<PlaylistEntity> { it.playlistId in pinnedIds }
                    .thenByDescending { it.createdAt }
            )
            LibrarySortMode.TITLE_ASC -> visible.sortedBy { it.name.lowercase() }
            LibrarySortMode.TITLE_DESC -> visible.sortedByDescending { it.name.lowercase() }
        }
    }

    // Group liked songs by artist for the working Artists tab (ArchiveTune style)
    val artistGroups = remember(likedSongs) {
        likedSongs.groupBy { it.artistName.trim().ifBlank { "Unknown Artist" } }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value.distinctBy { s -> s.songId } }
    }

    val primaryGlow = MaterialTheme.colorScheme.primaryContainer
    val secondaryGlow = MaterialTheme.colorScheme.tertiaryContainer

    fun togglePin(pl: PlaylistEntity) {
        val nextPinned = pl.playlistId !in pinnedIds
        pinnedIds = if (nextPinned) pinnedIds + pl.playlistId else pinnedIds - pl.playlistId
        scope.launch(Dispatchers.IO) {
            runCatching { db.playlistDao().upsertPlaylist(pl.copy(isPinned = nextPinned)) }
        }
        actionFeedbackText = if (nextPinned) "Pinned \"${pl.name}\"" else "Unpinned \"${pl.name}\""
    }

    fun deletePlaylist(pl: PlaylistEntity) {
        hiddenIds = hiddenIds + pl.playlistId
        scope.launch(Dispatchers.IO) {
            runCatching { db.playlistDao().deletePlaylist(pl.playlistId) }
        }
        actionFeedbackText = "Removed \"${pl.name}\""
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ArchiveTune tonal top glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val g1 = Brush.radialGradient(
                        0f to primaryGlow.copy(alpha = 0.45f),
                        1f to Color.Transparent,
                        center = Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = size.height * 0.7f,
                    )
                    val g2 = Brush.radialGradient(
                        0f to secondaryGlow.copy(alpha = 0.30f),
                        1f to Color.Transparent,
                        center = Offset(size.width * 0.90f, size.height * 0.25f),
                        radius = size.height * 0.5f,
                    )
                    onDrawBehind {
                        drawRect(g1)
                        drawRect(g2)
                    }
                },
        )

        LazyColumn(
            contentPadding = PaddingValues(bottom = 132.dp),
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (appearance.libraryGridPinchEnabled && activeViewMode == LibraryDefaultView.GRID) {
                        Modifier.pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                val next = pinchState.zoomBy(zoom)
                                if (next != gridColumns) gridColumns = next
                            }
                        }
                    } else Modifier
                ),
        ) {
            // 1. Midnight Instrument Hero Playlists Header Card
            item(key = "lib_header") {
                LibraryHeroHeaderCard(
                    playlistCount = playlists.size,
                    songCount = totalLibraryTracks,
                    downloadedCount = downloadCount,
                    sortMode = sortMode,
                    showSortMenu = showSortMenu,
                    onShowSortMenuChange = { showSortMenu = it },
                    onSelectSortMode = {
                        sortMode = it
                        showSortMenu = false
                    },
                    activeViewMode = activeViewMode,
                    onToggleViewMode = {
                        activeViewMode = if (activeViewMode == LibraryDefaultView.GRID) {
                            LibraryDefaultView.LIST
                        } else {
                            LibraryDefaultView.GRID
                        }
                    },
                    onCreatePlaylistClick = { showCreateDialog = true },
                )
            }

            // 2. Floating Morphing Filter Pill Tabs
            item(key = "lib_filter_tabs") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    filters.forEach { tab ->
                        val checked = tab == selectedFilter
                        val bg by animateColorAsState(
                            targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                            animationSpec = tween(180),
                            label = "libChipBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(180),
                            label = "libChipFg",
                        )
                        val radius by animateDpAsState(
                            targetValue = if (checked) 12.dp else 20.dp,
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                            label = "libChipRadius",
                        )
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedFilter = tab
                            },
                            color = bg,
                            contentColor = fg,
                            shape = RoundedCornerShape(radius),
                        ) {
                            Text(
                                text = tab,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (checked) FontWeight.Bold else FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            // Optional brief feedback pill
            actionFeedbackText?.let { msg ->
                item(key = "lib_feedback") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(msg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            IconButton(onClick = { actionFeedbackText = null }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            // 3. ALL VIEW: ArchiveTune Bento Quick Access + BitChord Hairline Folder Links + Playlists
            if (selectedFilter == "All") {
                item(key = "lib_bento_quick_access") {
                    LibraryQuickAccessBento(
                        likedCount = likedSongs.size,
                        downloadCount = downloadCount,
                        artistCount = artistGroups.size,
                        onLikedClick = { selectedFilter = "Liked Songs" },
                        onLikedPlay = {
                            if (likedSongs.isNotEmpty()) {
                                onPlayQueue?.invoke(likedSongs, 0) ?: onSongSelected(likedSongs.first())
                            }
                        },
                        onDownloadsClick = onOpenDownloads,
                        onArtistsClick = { selectedFilter = "Artists" },
                    )
                }

                item(key = "lib_compact_stats") {
                    LibraryStatsSummaryRow(
                        totalTracks = totalLibraryTracks,
                        totalLikes = likedSongs.size,
                        downloadCount = downloadCount,
                        totalPlayTimeMs = totalListeningTimeMs,
                    )
                }

                item(key = "lib_folder_links") {
                    BitChordFolderLinkList(
                        downloadCount = downloadCount,
                        likedCount = likedSongs.size,
                        showSpotify = appearance.enableSpotifyIntegration,
                        spotifyConnected = spotifyLoggedIn,
                        ytConnected = ytConnected,
                        ytSyncing = isSyncingYouTube,
                        ytError = youtubeError,
                        onDownloads = onOpenDownloads,
                        onScanLocal = {
                            onScanLocalFiles()
                            actionFeedbackText = "Scanning local audio files…"
                        },
                        onLiked = { selectedFilter = "Liked Songs" },
                        onSpotify = { selectedFilter = "Spotify" },
                        onSyncYouTube = { syncYouTubeLibrary() },
                    )
                }
            }

            // 4. PLAYLISTS SECTION (Shown on All & Playlists — BitChord persistent shelf)
            if (selectedFilter == "All" || selectedFilter == "Playlists") {
                item(key = "lib_playlists_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                    ) {
                        Text(
                            text = "Playlists",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    importEngine.reset()
                                    showImportSheet = true
                                }
                            ) {
                                Text("Import link", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = "${displayedPlaylists.size} · ${sortMode.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (displayedPlaylists.isEmpty()) {
                    item(key = "lib_playlists_empty_create") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            ContextualCreateCard(
                                icon = Icons.Rounded.Add,
                                title = "New playlist",
                                subtitle = "Build a custom crate",
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                            if (appearance.enableSpotifyIntegration) {
                                ContextualCreateCard(
                                    icon = Icons.Rounded.CloudSync,
                                    title = "Import Spotify",
                                    subtitle = if (spotifyLoggedIn) "Browse playlists" else "Connect account",
                                    onClick = { selectedFilter = "Spotify" },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else if (activeViewMode == LibraryDefaultView.GRID) {
                    val cols = gridColumns.coerceIn(2, 4)
                    val rows = displayedPlaylists.chunked(cols)
                    itemsIndexed(
                        items = rows,
                        key = { rIdx, row -> "pl_grid_row_${rIdx}_${row.first().playlistId}" },
                    ) { _, row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            row.forEach { pl ->
                                PlaylistGridCard(
                                    playlist = pl,
                                    isPinned = pl.playlistId in pinnedIds,
                                    artRadius = artRadius,
                                    onClick = { activePlaylist = pl },
                                    onTogglePin = { togglePin(pl) },
                                    onDelete = { deletePlaylist(pl) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(cols - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = displayedPlaylists,
                        key = { idx, pl -> "pl_list_${idx}_${pl.playlistId}" },
                    ) { _, pl ->
                        PlaylistListRow(
                            playlist = pl,
                            isPinned = pl.playlistId in pinnedIds,
                            artRadius = artRadius,
                            onClick = { activePlaylist = pl },
                            onTogglePin = { togglePin(pl) },
                            onDelete = { deletePlaylist(pl) },
                        )
                    }
                }
            }

            // 5b. APPLE MUSIC TAB
            if (selectedFilter == "Apple Music") {
                item(key = "lib_apple_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Apple Music Playlists",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (appleLoggedIn) {
                                    TextButton(
                                        onClick = {
                                            importEngine.startAppleLibrarySongs()
                                            showImportSheet = true
                                        }
                                    ) {
                                        Text("Import Library")
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        importEngine.reset()
                                        showImportSheet = true
                                    }
                                ) {
                                    Text("From Link")
                                }
                                TextButton(onClick = { loadApplePlaylists() }) {
                                    Text(if (isLoadingApple) "Syncing…" else "Refresh")
                                }
                            }
                        }

                        if (!appleLoggedIn) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = LibraryCardLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Connect Apple Music to browse and import your playlists, or paste any public playlist link.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        androidx.compose.material3.Button(
                                            onClick = {
                                                (context as? android.app.Activity)?.let { act ->
                                                    appleAuth.launchLoginDialog(act) { ok, msg ->
                                                        appleLoggedIn = ok
                                                        actionFeedbackText = msg
                                                        if (ok) loadApplePlaylists()
                                                    }
                                                }
                                            },
                                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFFA243C)
                                            )
                                        ) {
                                            Text("Connect Apple Music", color = Color.White)
                                        }
                                    }
                                }
                            }
                        } else if (applePlaylists.isEmpty()) {
                            val activeError = appleError ?: appleAuth.lastError
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = LibraryCardLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isLoadingApple -> "Loading Apple Music playlists…"
                                            !activeError.isNullOrBlank() -> activeError
                                            else -> "No Apple Music playlists found yet"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (!activeError.isNullOrBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (!activeError.isNullOrBlank()) {
                                        TextButton(onClick = { loadApplePlaylists() }) {
                                            Text(if (isLoadingApple) "Retrying…" else "Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = applePlaylists,
                    key = { idx, obj -> "am_${idx}_${obj.optString("id", idx.toString())}" },
                ) { _, obj ->
                    val amId = obj.optString("id")
                    val name = obj.optString("name", "Apple Music Playlist")
                    val desc = obj.optString("description")
                    val imgUrl = obj.optString("artworkUrl").takeIf { it.isNotBlank() }
                    Surface(
                        onClick = {
                            importEngine.startAppleLibraryPlaylist(
                                playlistId = amId,
                                name = name,
                                artworkUrl = imgUrl.orEmpty(),
                                description = desc
                            )
                            showImportSheet = true
                        },
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = LibraryCardLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFFA243C).copy(alpha = 0.16f)),
                            ) {
                                if (imgUrl != null) {
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color(0xFFFA243C),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = desc.ifBlank { "Tap to match & import" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Import",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 5. SPOTIFY TAB
            if (selectedFilter == "Spotify") {
                item(key = "lib_spotify_section") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Spotify Playlists",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (spotifyLoggedIn) {
                                    TextButton(
                                        onClick = {
                                            importEngine.startSpotifyLikedSongs()
                                            showImportSheet = true
                                        }
                                    ) {
                                        Text("Import Liked")
                                    }
                                }
                                TextButton(onClick = { loadSpotifyPlaylists() }) {
                                    Text(if (isLoadingSpotify) "Syncing…" else "Refresh")
                                }
                            }
                        }
                        if (spotifyPlaylists.isEmpty()) {
                            val activeError = spotifyError ?: spotifyAuth.lastError
                            Surface(
                                color = if (!activeError.isNullOrBlank()) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shape = LibraryCardExtraLarge,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = if (!activeError.isNullOrBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = when {
                                            !spotifyLoggedIn -> "Connect Spotify in Settings › Account Sync"
                                            !activeError.isNullOrBlank() -> activeError
                                            else -> "No Spotify playlists found yet"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        color = if (!activeError.isNullOrBlank()) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    if (spotifyLoggedIn && !activeError.isNullOrBlank()) {
                                        Spacer(Modifier.height(10.dp))
                                        TextButton(onClick = { loadSpotifyPlaylists() }) {
                                            Text(if (isLoadingSpotify) "Retrying…" else "Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(
                    items = spotifyPlaylists,
                    key = { idx, obj -> "sp_${idx}_${obj.optString("id", idx.toString())}" },
                ) { _, obj ->
                    val spotifyId = obj.optString("id")
                    val name = obj.optString("name", "Spotify Playlist")
                    val tracksCount = obj.optInt("tracksCount", obj.optJSONObject("tracks")?.optInt("total", 0) ?: 0)
                    val imgUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() }
                        ?: obj.optJSONArray("images")?.optJSONObject(0)?.optString("url")
                    Surface(
                        onClick = {
                            importEngine.startSpotifyLibraryPlaylist(
                                playlistId = spotifyId,
                                name = name,
                                artworkUrl = imgUrl.orEmpty()
                            )
                            showImportSheet = true
                        },
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = LibraryCardLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                if (!imgUrl.isNullOrBlank()) {
                                    AsyncImage(model = imgUrl, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$tracksCount tracks · Tap to import", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.Add, contentDescription = "Import", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // 6. LIKED SONGS TAB
            if (selectedFilter == "Liked Songs") {
                item(key = "lib_liked_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    ) {
                        Text("Liked Songs (${likedSongs.size})", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        if (likedSongs.isNotEmpty()) {
                            FilledTonalIconButton(onClick = { onPlayQueue?.invoke(likedSongs.shuffled(), 0) ?: onSongSelected(likedSongs.first()) }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle Liked")
                            }
                        }
                    }
                }
                if (likedSongs.isEmpty()) {
                    item(key = "lib_liked_empty") {
                        LibraryEmptyStateCard(
                            icon = Icons.Rounded.Favorite,
                            title = "No liked songs yet",
                            subtitle = "Tap the heart on any track to save it here.",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = likedSongs.distinctBy { it.songId },
                        key = { idx, song -> "liked_${idx}_${song.songId}" },
                    ) { index, song ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayQueue?.invoke(likedSongs, index) ?: onSongSelected(song) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                if (!song.coverUrl.isNullOrBlank()) {
                                    AsyncImage(model = song.coverUrl, contentDescription = song.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artistName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // 7. OFFLINE TAB
            if (selectedFilter == "Offline") {
                item(key = "lib_offline_panel") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = LibraryCardExtraLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, LibraryCardLarge),
                                ) {
                                    Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Column {
                                    Text("Offline Downloads", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("$downloadCount tracks cached on device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Button(onClick = onOpenDownloads, modifier = Modifier.fillMaxWidth()) {
                                Text("Open Downloads Manager")
                            }
                        }
                    }
                }
            }

            // 8. ARTISTS TAB (Fixed — previously blank!)
            if (selectedFilter == "Artists") {
                item(key = "lib_artists_header") {
                    Text(
                        text = "Artists (${artistGroups.size})",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
                if (artistGroups.isEmpty()) {
                    item(key = "lib_artists_empty") {
                        LibraryEmptyStateCard(
                            icon = Icons.Rounded.Person,
                            title = "No artists yet",
                            subtitle = "Like songs or scan local audio to build your artist shelf.",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = artistGroups,
                        key = { idx, pair -> "artist_${idx}_${pair.first}" },
                    ) { _, (artistName, artistSongs) ->
                        val leadArt = artistSongs.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayQueue?.invoke(artistSongs, 0) ?: onSongSelected(artistSongs.first()) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(LibraryCookieShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            ) {
                                if (!leadArt.isNullOrBlank()) {
                                    AsyncImage(model = leadArt, contentDescription = artistName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artistName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${artistSongs.size} saved ${if (artistSongs.size == 1) "track" else "tracks"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledTonalIconButton(onClick = { onPlayQueue?.invoke(artistSongs, 0) ?: onSongSelected(artistSongs.first()) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Artist")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var newName by remember { mutableStateOf("") }
        var newDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newDesc, onValueChange = { newDesc = it }, label = { Text("Description (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed, newDesc.trim())
                            showCreateDialog = false
                            actionFeedbackText = "Created \"$trimmed\""
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showImportSheet) {
        PlaylistImportSheet(
            engine = importEngine,
            onDismiss = { showImportSheet = false },
            onSaved = { _, count ->
                actionFeedbackText = "Imported $count tracks"
            }
        )
    }
}

@Composable
private fun LibraryHeroHeaderCard(
    playlistCount: Int,
    songCount: Int,
    downloadedCount: Int,
    sortMode: LibrarySortMode,
    showSortMenu: Boolean,
    onShowSortMenuChange: (Boolean) -> Unit,
    onSelectSortMode: (LibrarySortMode) -> Unit,
    activeViewMode: LibraryDefaultView,
    onToggleViewMode: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            // Top row: Overlapping badge icon + "Library" kicker / "Your Playlists" title + Sort/View toggles
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.size(60.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                    ),
                                ),
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                RoundedCornerShape(18.dp),
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    // Overlapping small vinyl / music disc accent
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                    Text(
                        text = "Your Playlists",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box {
                        FilledTonalIconButton(
                            onClick = { onShowSortMenuChange(true) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                            ),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SortByAlpha,
                                contentDescription = "Sort",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { onShowSortMenuChange(false) },
                        ) {
                            LibrarySortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (mode == sortMode) "✓  ${mode.label}" else mode.label,
                                            fontWeight = if (mode == sortMode) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = { onSelectSortMode(mode) },
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onToggleViewMode,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                        ),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (activeViewMode == LibraryDefaultView.GRID) {
                                Icons.AutoMirrored.Rounded.ViewList
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = "Toggle View",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // 3 crisp stat counters row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                LibraryHeroStatItem(
                    count = "$playlistCount",
                    label = "playlists",
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                )
                LibraryHeroStatItem(
                    count = "$songCount",
                    label = "songs",
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                )
                LibraryHeroStatItem(
                    count = "$downloadedCount",
                    label = "Downloaded",
                    modifier = Modifier.weight(1f),
                )
            }

            // Wide full-width rounded pill "+ Create playlist" button
            Button(
                onClick = onCreatePlaylistClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(vertical = 13.dp, horizontal = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Create playlist",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.1.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LibraryHeroStatItem(
    count: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        Text(
            text = count,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun LibraryQuickAccessBento(
    likedCount: Int,
    downloadCount: Int,
    artistCount: Int,
    onLikedClick: () -> Unit,
    onLikedPlay: () -> Unit,
    onDownloadsClick: () -> Unit,
    onArtistsClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Tall left Liked Songs hero tile (ArchiveTune style)
        Surface(
            onClick = onLikedClick,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = LibraryCardExtraLarge,
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight(),
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.primary, LibraryCookieShape)
                        .align(Alignment.TopStart),
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                }
                if (likedCount > 0) {
                    FilledTonalIconButton(
                        onClick = onLikedPlay,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier.size(34.dp).align(Alignment.TopEnd),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Liked", modifier = Modifier.size(18.dp))
                    }
                }
                Column(modifier = Modifier.align(Alignment.BottomStart)) {
                    Text("$likedCount", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold))
                    Text("Liked Songs", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                }
            }
        }

        // Right stacked Downloads + Artists tiles
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Surface(
                onClick = onDownloadsClick,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 14.dp),
                ) {
                    Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Downloads", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        Text("$downloadCount offline", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Surface(
                onClick = onArtistsClick,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 14.dp),
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Artists", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        Text("$artistCount saved", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryStatsSummaryRow(
    totalTracks: Int,
    totalLikes: Int,
    downloadCount: Int,
    totalPlayTimeMs: Long,
) {
    val timeLabel = remember(totalPlayTimeMs) {
        val totalMinutes = (totalPlayTimeMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            totalMinutes > 0L -> "${totalMinutes}m"
            else -> "0m"
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            LibraryStatCell(value = "$totalTracks", label = "Tracks", modifier = Modifier.weight(1f))
            LibraryStatDivider()
            LibraryStatCell(value = "$totalLikes", label = "Likes", modifier = Modifier.weight(1f))
            LibraryStatDivider()
            LibraryStatCell(value = "$downloadCount", label = "Offline", modifier = Modifier.weight(1f))
            LibraryStatDivider()
            LibraryStatCell(value = timeLabel, label = "Listened", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LibraryStatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun LibraryStatDivider() {
    Box(
        modifier = Modifier
            .width(0.75.dp)
            .height(24.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    )
}

@Composable
private fun BitChordFolderLinkList(
    downloadCount: Int,
    likedCount: Int,
    showSpotify: Boolean,
    spotifyConnected: Boolean,
    ytConnected: Boolean,
    ytSyncing: Boolean,
    ytError: String?,
    onDownloads: () -> Unit,
    onScanLocal: () -> Unit,
    onLiked: () -> Unit,
    onSpotify: () -> Unit,
    onSyncYouTube: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = LibraryCardExtraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column {
            FolderLinkRow(Icons.Rounded.DownloadDone, "Downloads", "$downloadCount tracks", onDownloads)
            HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FolderLinkRow(Icons.Rounded.FolderOpen, "Local Music", "Scan device storage", onScanLocal)
            HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FolderLinkRow(Icons.Rounded.Favorite, "Liked Songs", "$likedCount saved", onLiked)
            HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FolderLinkRow(
                icon = Icons.Rounded.CloudSync,
                title = "YouTube Music",
                subtitle = when {
                    ytSyncing -> "Syncing…"
                    !ytError.isNullOrBlank() -> "Error · Tap to retry"
                    ytConnected -> "Connected · Tap to sync"
                    else -> "Sign in via Settings"
                },
                onClick = onSyncYouTube,
                subtitleColor = if (!ytError.isNullOrBlank()) MaterialTheme.colorScheme.error else null,
            )
            if (showSpotify) {
                HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                FolderLinkRow(
                    Icons.Rounded.CloudSync,
                    "Spotify Library",
                    if (spotifyConnected) "Connected" else "Connect to import",
                    onSpotify,
                )
            }
        }
    }
}

@Composable
private fun FolderLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    subtitleColor: Color? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ContextualCreateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = LibraryCardExtraLarge,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridCard(
    playlist: PlaylistEntity,
    isPinned: Boolean,
    artRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = LibraryCardExtraLarge,
        modifier = modifier
            .clip(LibraryCardExtraLarge)
            .combinedClickable(onClick = onClick, onLongClick = { showMenu = true }),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artRadius))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                if (!playlist.coverUrl.isNullOrBlank()) {
                    AsyncImage(model = playlist.coverUrl, contentDescription = playlist.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                }
                if (isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(16.dp),
                    )
                }
                Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isPinned) "Unpin" else "Pin to top") },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                            onClick = { showMenu = false; onTogglePin() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                            onClick = { showMenu = false; onDelete() },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(playlist.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(playlist.description?.takeIf { it.isNotBlank() } ?: "Playlist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlaylistListRow(
    playlist: PlaylistEntity,
    isPinned: Boolean,
    artRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(artRadius.coerceAtMost(12.dp)))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (!playlist.coverUrl.isNullOrBlank()) {
                AsyncImage(model = playlist.coverUrl, contentDescription = playlist.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isPinned) {
                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                }
                Text(playlist.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(playlist.description?.takeIf { it.isNotBlank() } ?: "Playlist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(
                    text = { Text(if (isPinned) "Unpin" else "Pin to top") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                    onClick = { showMenu = false; onTogglePin() },
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                    onClick = { showMenu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = LibraryCardExtraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(28.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
