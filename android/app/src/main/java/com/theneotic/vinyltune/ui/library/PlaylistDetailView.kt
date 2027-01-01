package com.theneotic.vinyltune.ui.library

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.rememberAsyncImagePainter
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

private enum class PlaylistSort(val label: String) {
    CUSTOM("Custom order"),
    TITLE("Title A–Z"),
    ARTIST("Artist A–Z"),
    DURATION("Duration")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailView(
    playlist: PlaylistEntity,
    database: VinyltuneDatabase,
    onSongSelected: (SongEntity) -> Unit,
    onPlayQueue: ((List<SongEntity>, Int) -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var currentPlaylist by remember { mutableStateOf(playlist) }
    var songs by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var showMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(PlaylistSort.CUSTOM) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(playlist.name) }
    var editDesc by remember { mutableStateOf(playlist.description ?: "") }

    val isVirtual = playlist.playlistId.endsWith("_virtual")
    val showTopBarTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220 } }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch(Dispatchers.IO) {
                try {
                    val coversDir = File(context.filesDir, "playlist_covers")
                    if (!coversDir.exists()) coversDir.mkdirs()
                    val targetFile = File(coversDir, "${playlist.playlistId}_cover.jpg")
                    context.contentResolver.openInputStream(selectedUri)?.use { input ->
                        targetFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    val updated = currentPlaylist.copy(coverUrl = targetFile.absolutePath)
                    currentPlaylist = updated
                    database.playlistDao().upsertPlaylist(updated)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to copy playlist cover")
                }
            }
        }
    }

    LaunchedEffect(playlist.playlistId) {
        isLoading = true
        songs = when {
            playlist.playlistId == "liked_songs_virtual" -> database.songDao().getLikedSongs()
            playlist.playlistId.startsWith("top_") -> {
                val prefs = context.getSharedPreferences("vinyltune_content_prefs", Context.MODE_PRIVATE)
                val topSize = prefs.getString("top_size", "50")?.toIntOrNull() ?: 50
                database.songDao().getTopPlayedSongs(topSize)
            }
            playlist.playlistId == "forgotten_gems_virtual" -> {
                val lib = database.songDao().getLibrarySongs()
                val forgotten = lib.filter { it.playCount > 1 }.reversed()
                if (forgotten.isNotEmpty()) forgotten.take(50) else lib.take(50)
            }
            playlist.playlistId == "recently_added_virtual" -> database.songDao().getLibrarySongs().reversed().take(50)
            playlist.playlistId.startsWith("spotify_") -> {
                val fromDb = database.playlistDao().getSongsForPlaylist(playlist.playlistId)
                if (fromDb.isNotEmpty()) {
                    fromDb
                } else {
                    try {
                        val spId = playlist.playlistId.removePrefix("spotify_")
                        val auth = com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager(context)
                        val tracksJson = auth.getPlaylistTracks(spId)
                        val loaded = mutableListOf<SongEntity>()
                        for (i in 0 until tracksJson.length()) {
                            val t = tracksJson.getJSONObject(i)
                            loaded.add(
                                SongEntity(
                                    songId = "spotify_" + t.optString("id"),
                                    title = t.optString("title"),
                                    artistName = t.optString("artist"),
                                    albumTitle = t.optString("album"),
                                    durationMs = t.optLong("durationMs", 0L),
                                    coverUrl = t.optString("coverUrl")
                                )
                            )
                        }
                        if (loaded.isNotEmpty()) database.songDao().upsertSongs(loaded)
                        loaded
                    } catch (e: Exception) {
                        Timber.e(e, "Error loading spotify playlist tracks")
                        emptyList()
                    }
                }
            }
            else -> database.playlistDao().getSongsForPlaylist(playlist.playlistId)
        }
        isLoading = false
    }

    val displayedSongs = remember(songs, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) songs else songs.filter {
            it.title.lowercase().contains(q) || it.artistName.lowercase().contains(q)
        }
        when (sortMode) {
            PlaylistSort.CUSTOM -> filtered
            PlaylistSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            PlaylistSort.ARTIST -> filtered.sortedBy { it.artistName.lowercase() }
            PlaylistSort.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return String.format("%d:%02d", totalSec / 60, totalSec % 60)
    }

    val totalDurationMs = remember(songs) { songs.sumOf { it.durationMs } }
    val totalMinutes = totalDurationMs / (1000 * 60)
    val durationLabel = remember(totalMinutes) {
        if (totalMinutes >= 60) "${totalMinutes / 60} hr ${totalMinutes % 60} min"
        else "$totalMinutes min"
    }
    val heroArt = currentPlaylist.coverUrl?.takeIf { it.isNotBlank() }
        ?: songs.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl

    val backdropGradient = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
            MaterialTheme.colorScheme.background
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 140.dp)
        ) {
            // Immersive Editorial Hero Header
            item(key = "hero_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(backdropGradient)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 24.dp, end = 24.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Large centered artwork sleeve
                    Box(
                        modifier = Modifier
                            .size(216.dp)
                            .shadow(18.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(enabled = !isVirtual) { coverPickerLauncher.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!heroArt.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(heroArt),
                                contentDescription = currentPlaylist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(72.dp)
                            )
                        }
                        if (!isVirtual) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = "Change cover", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        text = currentPlaylist.name,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = buildString {
                            append("${songs.size} songs")
                            if (totalMinutes > 0) append(" • $durationLabel")
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!currentPlaylist.description.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = currentPlaylist.description!!,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    // Immersive Action Pill Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (displayedSongs.isNotEmpty()) {
                                    val shuffled = displayedSongs.shuffled()
                                    onPlayQueue?.invoke(shuffled, 0) ?: onSongSelected(shuffled.first())
                                }
                            },
                            enabled = displayedSongs.isNotEmpty(),
                            modifier = Modifier.size(46.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                        }

                        Button(
                            onClick = {
                                if (displayedSongs.isNotEmpty()) {
                                    onPlayQueue?.invoke(displayedSongs, 0) ?: onSongSelected(displayedSongs.first())
                                }
                            },
                            enabled = displayedSongs.isNotEmpty(),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        Box {
                            FilledTonalIconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.size(46.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                PlaylistSort.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                mode.label,
                                                fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sortMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            sortMode = mode
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSearch) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search in playlist…") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp)
                        )
                    }
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else if (displayedSongs.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.MusicOff, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching tracks" else "No songs in this playlist yet",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(displayedSongs, key = { idx, song -> "${song.songId}_$idx" }) { index, song ->
                    Surface(
                        onClick = {
                            onPlayQueue?.invoke(displayedSongs, index) ?: onSongSelected(song)
                        },
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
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
                                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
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

                            if (song.durationMs > 0L) {
                                Text(
                                    text = formatDuration(song.durationMs),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }

                            if (!isVirtual) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            database.playlistDao().removeSongFromPlaylist(currentPlaylist.playlistId, song.songId)
                                            songs = database.playlistDao().getSongsForPlaylist(currentPlaylist.playlistId)
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Translucent Sticky Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (showTopBarTitle) MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    else Color.Transparent
                )
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = if (showTopBarTitle) currentPlaylist.name else "",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showSearch = !showSearch }) {
                Icon(
                    if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onBackground)
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Start Radio", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            if (displayedSongs.isNotEmpty()) {
                                onPlayQueue?.invoke(displayedSongs, 0) ?: onSongSelected(displayedSongs.first())
                            }
                        }
                    )
                    if (!isVirtual) {
                        DropdownMenuItem(
                            text = { Text("Edit Details", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                editName = currentPlaylist.name
                                editDesc = currentPlaylist.description ?: ""
                                showEditDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Change Cover", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                coverPickerLauncher.launch("image/*")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (currentPlaylist.isPinned) "Unpin Playlist" else "Pin to Top", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                scope.launch {
                                    val updated = currentPlaylist.copy(isPinned = !currentPlaylist.isPinned)
                                    currentPlaylist = updated
                                    database.playlistDao().upsertPlaylist(updated)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Playlist", color = MaterialTheme.colorScheme.error, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                scope.launch {
                                    database.playlistDao().deletePlaylist(currentPlaylist.playlistId)
                                    onBack()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editDesc, onValueChange = { editDesc = it }, label = { Text("Description") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEditDialog = false
                        scope.launch {
                            val updated = currentPlaylist.copy(name = editName.trim(), description = editDesc.trim())
                            currentPlaylist = updated
                            database.playlistDao().upsertPlaylist(updated)
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}
