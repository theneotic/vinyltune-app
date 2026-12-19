package com.theneotic.vinyltune.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch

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
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context) }
    var activePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val pinchState = remember(appearance.libraryGridColumns) { LibraryGridPinch(appearance.libraryGridColumns) }
    var gridColumns by remember(appearance.libraryGridColumns) {
        mutableIntStateOf(appearance.libraryGridColumns.coerceIn(LibraryGridColumnsRange))
    }
    var activeViewMode by remember(appearance.libraryDefaultView) { mutableStateOf(appearance.libraryDefaultView) }
    val cardRadius = appearance.customCornerRadiusDp.dp
    val artRadius = appearance.artworkShape.radius.coerceAtMost(24.dp)

    val prefs = remember { context.getSharedPreferences("vinyltune_content_prefs", android.content.Context.MODE_PRIVATE) }
    val topSize = remember { prefs.getString("top_size", "50")?.toIntOrNull() ?: 50 }

    if (activePlaylist != null) {
        PlaylistDetailView(
            playlist = activePlaylist!!,
            database = db,
            onSongSelected = onSongSelected,
            onPlayQueue = onPlayQueue,
            onBack = { activePlaylist = null },
            modifier = modifier
        )
        return
    }
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = remember(appearance.enableSpotifyIntegration) {
        if (appearance.enableSpotifyIntegration) {
            listOf("All", "Playlists", "Spotify", "Liked Songs", "Offline", "Artists")
        } else {
            listOf("All", "Playlists", "Liked Songs", "Offline", "Artists")
        }
    }
    val spotifyAuth = remember { com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager(context) }
    var spotifyLoggedIn by remember { mutableStateOf(spotifyAuth.isLoggedIn()) }
    var spotifyPlaylists by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
    var isLoadingSpotify by remember { mutableStateOf(false) }

    val loadSpotifyPlaylists = remember(scope) {
        {
            if (spotifyAuth.isLoggedIn()) {
                isLoadingSpotify = true
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val arr = spotifyAuth.fetchSpotifyPlaylists()
                        val list = mutableListOf<org.json.JSONObject>()
                        for (i in 0 until arr.length()) {
                            list.add(arr.getJSONObject(i))
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            spotifyPlaylists = list
                            spotifyLoggedIn = true
                            isLoadingSpotify = false
                        }
                    } catch (e: Exception) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            isLoadingSpotify = false
                        }
                    }
                }
            } else {
                spotifyLoggedIn = false
                spotifyPlaylists = emptyList()
            }
        }
    }

    LaunchedEffect(appearance.enableSpotifyIntegration) {
        if (appearance.enableSpotifyIntegration) loadSpotifyPlaylists()
    }
    val deduplicator = remember { com.theneotic.vinyltune.data.local.playlist.PlaylistDeduplicator(db) }
    val togetherHost = remember { com.theneotic.vinyltune.data.remote.together.MusicTogetherHost() }
    var showTogetherDialog by remember { mutableStateOf(false) }
    var actionFeedbackText by remember { mutableStateOf<String?>(null) }

    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistDesc by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YOUR LIBRARY",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Cycle Grid / List / Compact view mode
                IconButton(
                    onClick = {
                        activeViewMode = when (activeViewMode) {
                            LibraryDefaultView.LIST -> LibraryDefaultView.GRID
                            LibraryDefaultView.GRID -> LibraryDefaultView.COMPACT_ROWS
                            LibraryDefaultView.COMPACT_ROWS -> LibraryDefaultView.LIST
                        }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = when (activeViewMode) {
                            LibraryDefaultView.GRID -> Icons.Rounded.GridView
                            LibraryDefaultView.COMPACT_ROWS -> Icons.Rounded.ViewHeadline
                            LibraryDefaultView.LIST -> Icons.Rounded.ViewList
                        },
                        contentDescription = "Switch View",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                // Music Together Live Session Button — gated by Listen Together flag
                if (appearance.enableListenTogether) {
                    IconButton(
                        onClick = { showTogetherDialog = true },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = "Music Together", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                // Scan Local Files Button
                IconButton(
                    onClick = onScanLocalFiles,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = "Scan Local Audio", tint = MaterialTheme.colorScheme.primary)
                }

                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Playlist", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Filter Pills
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            items(filters) { filter ->
                val isSelected = filter == selectedFilter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = filter,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        LazyColumn(
            modifier = if (appearance.libraryGridPinchEnabled && activeViewMode == LibraryDefaultView.GRID) {
                Modifier.pointerInput(pinchState) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            gridColumns = pinchState.zoomBy(zoom)
                        }
                    }
                }
            } else Modifier,
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(if (activeViewMode == LibraryDefaultView.COMPACT_ROWS) 6.dp else 12.dp)
        ) {
            // Liked Songs Quick Card
            if (selectedFilter == "All" || selectedFilter == "Liked Songs") {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                activePlaylist = PlaylistEntity(
                                    playlistId = "liked_songs_virtual",
                                    name = "Liked Songs",
                                    description = "${likedSongs.size} tracks favorited"
                                )
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CrimsonVelvet.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = CrimsonVelvet, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Liked Songs", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("${likedSongs.size} tracks favorited", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.PlayCircleFilled, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    }
                }
            }

            // Offline Vault Quick Card
            if (selectedFilter == "All" || selectedFilter == "Offline") {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onOpenDownloads() }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldForest.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = EmeraldForest, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline Vault", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("$downloadCount tracks saved on device", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Spotify Connected Playlists Quick Card — gated by Spotify flag
            if (appearance.enableSpotifyIntegration && (selectedFilter == "All" || selectedFilter == "Playlists" || selectedFilter == "Spotify")) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                if (spotifyLoggedIn) {
                                    selectedFilter = "Spotify"
                                } else {
                                    val act = context as? android.app.Activity
                                    if (act != null) {
                                        spotifyAuth.launchLoginDialog(act) { success, _ ->
                                            if (success) {
                                                spotifyLoggedIn = true
                                                loadSpotifyPlaylists()
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1DB954).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF1DB954), modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Spotify Playlists", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (spotifyLoggedIn) "${spotifyPlaylists.size} playlists connected • Tap to view"
                                else "Connect Spotify account to sync playlists",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            if (spotifyLoggedIn) Icons.Rounded.ChevronRight else Icons.Rounded.Login,
                            contentDescription = null,
                            tint = if (spotifyLoggedIn) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF1DB954)
                        )
                    }
                }
            }

            // Smart Auto-Curated Playlists
            if (selectedFilter == "All" || selectedFilter == "Playlists") {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "SMART AUTO-PLAYLISTS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            Card(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        activePlaylist = PlaylistEntity(
                                            playlistId = "top_${topSize}_virtual",
                                            name = "Top $topSize Most Spun",
                                            description = "Your highest rotation"
                                        )
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Whatshot, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Top $topSize Most Spun", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Your highest rotation", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        item {
                            Card(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        activePlaylist = PlaylistEntity(
                                            playlistId = "forgotten_gems_virtual",
                                            name = "Forgotten Gems",
                                            description = "Rediscover past spins"
                                        )
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF9C27B0).copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.HistoryToggleOff, contentDescription = null, tint = Color(0xFFCE93D8), modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Forgotten Gems", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Rediscover past spins", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        item {
                            Card(
                                modifier = Modifier
                                    .width(150.dp)
                                    .clickable {
                                        activePlaylist = PlaylistEntity(
                                            playlistId = "recently_added_virtual",
                                            name = "Recently Added",
                                            description = "Fresh tracks in library"
                                        )
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF00BCD4).copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = Color(0xFF80DEEA), modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Recently Added", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Fresh tracks in library", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Spotify Playlists Dedicated View
            if (selectedFilter == "Spotify" || (selectedFilter == "All" && spotifyLoggedIn && spotifyPlaylists.isNotEmpty())) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SPOTIFY PLAYLISTS (${spotifyPlaylists.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = Color(0xFF1DB954)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isLoadingSpotify) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF1DB954))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            IconButton(onClick = { loadSpotifyPlaylists() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color(0xFF1DB954), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (!spotifyLoggedIn) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Spotify Account Not Connected", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Log in to your Spotify account to import all your playlists and liked songs directly into VinylTune.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        val act = context as? android.app.Activity
                                        if (act != null) {
                                            spotifyAuth.launchLoginDialog(act) { success, _ ->
                                                if (success) {
                                                    spotifyLoggedIn = true
                                                    loadSpotifyPlaylists()
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954), contentColor = Color.White)
                                ) {
                                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Log In With Spotify")
                                }
                            }
                        }
                    }
                } else if (spotifyPlaylists.isEmpty() && !isLoadingSpotify) {
                    item {
                        Text(
                            text = "No Spotify playlists found in your account.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(spotifyPlaylists) { spPl ->
                        val spId = spPl.optString("id")
                        val spName = spPl.optString("name", "Spotify Playlist")
                        val spTracksCount = spPl.optInt("tracksCount", 0)
                        val spCover = spPl.optString("coverUrl")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    activePlaylist = PlaylistEntity(
                                        playlistId = "spotify_$spId",
                                        name = spName,
                                        description = "$spTracksCount tracks • Spotify Playlist",
                                        coverUrl = spCover
                                    )
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1DB954).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (spCover.isNotBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(spCover),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF1DB954))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$spTracksCount tracks • Spotify", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Playlists Header
            if (selectedFilter == "All" || selectedFilter == "Playlists") {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "PLAYLISTS (${playlists.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (playlists.isEmpty()) {
                    item {
                        Text(
                            text = "No custom playlists created yet. Tap '+' to create your first vinyl record mix.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else if (activeViewMode == LibraryDefaultView.GRID) {
                    items(playlists.chunked(gridColumns.coerceIn(2, 5))) { rowPlaylists ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPlaylists.forEach { pl ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(cardRadius))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { activePlaylist = pl }
                                        .padding(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(artRadius))
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!pl.coverUrl.isNullOrBlank()) {
                                            Image(
                                                painter = rememberAsyncImagePainter(pl.coverUrl),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(pl.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            repeat((gridColumns.coerceIn(2, 5) - rowPlaylists.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(playlists) { pl ->
                        val compact = activeViewMode == LibraryDefaultView.COMPACT_ROWS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(if (compact) 8.dp else cardRadius))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { activePlaylist = pl }
                                .padding(if (compact) 8.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 36.dp else 48.dp)
                                    .clip(RoundedCornerShape(if (compact) 6.dp else artRadius))
                                    .background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!pl.coverUrl.isNullOrBlank()) {
                                    Image(
                                        painter = rememberAsyncImagePainter(pl.coverUrl),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(pl.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                    if (pl.isPinned) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Text(pl.description ?: "Vinyltune Playlist", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            var showMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Clean Duplicate Songs", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            scope.launch {
                                                val res = deduplicator.deduplicatePlaylist(pl.playlistId)
                                                actionFeedbackText = if (res.duplicatesRemoved > 0) "Cleaned ${res.duplicatesRemoved} duplicate tracks from ${pl.name}" else "No duplicate tracks found in ${pl.name}"
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (pl.isPinned) "Unpin Playlist" else "Pin to Top", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            scope.launch {
                                                db.playlistDao().upsertPlaylist(pl.copy(isPinned = !pl.isPinned))
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Playlist", color = Color(0xFFFF5252), fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            scope.launch {
                                                db.playlistDao().deletePlaylist(pl.playlistId)
                                                actionFeedbackText = "Deleted playlist ${pl.name}"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Playlist Dialog
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Playlist Name") },
                        placeholder = { Text("e.g. Late Night Vinyl") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPlaylistDesc,
                        onValueChange = { newPlaylistDesc = it },
                        label = { Text("Description") },
                        placeholder = { Text("Audiophile session tracks") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName.trim(), newPlaylistDesc.trim())
                            newPlaylistName = ""
                            newPlaylistDesc = ""
                            showCreateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showTogetherDialog) {
        com.theneotic.vinyltune.ui.component.MusicTogetherDialog(
            togetherHost = togetherHost,
            onDismiss = { showTogetherDialog = false }
        )
    }

    if (!actionFeedbackText.isNullOrBlank()) {
        LaunchedEffect(actionFeedbackText) {
            kotlinx.coroutines.delay(3500)
            actionFeedbackText = null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 90.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary))
            ) {
                Text(
                    text = actionFeedbackText!!,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}
