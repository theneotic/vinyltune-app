package com.theneotic.vinyltune.ui.library

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    var currentPlaylist by remember { mutableStateOf(playlist) }
    var songs by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var showMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(playlist.name) }
    var editDesc by remember { mutableStateOf(playlist.description ?: "") }

    val isVirtual = playlist.playlistId.endsWith("_virtual")

    // Image picker launcher for playlist custom cover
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
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    val path = targetFile.absolutePath
                    val updated = currentPlaylist.copy(coverUrl = path)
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
                    if (loaded.isNotEmpty()) {
                        database.songDao().upsertSongs(loaded)
                    }
                    loaded
                } catch (e: Exception) {
                    Timber.e(e, "Error loading spotify playlist tracks")
                    emptyList()
                }
            }
            else -> database.playlistDao().getSongsForPlaylist(playlist.playlistId)
        }
        isLoading = false
    }

    fun formatDuration(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%02d:%02d", min, sec)
    }

    val totalDurationMs = remember(songs) { songs.sumOf { it.durationMs } }
    val totalMinutes = totalDurationMs / (1000 * 60)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top App Bar with back navigation & 3-dots menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = currentPlaylist.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Start Radio", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            if (songs.isNotEmpty()) {
                                onPlayQueue?.invoke(songs, 0) ?: onSongSelected(songs.first())
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Play All", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            if (songs.isNotEmpty()) {
                                onPlayQueue?.invoke(songs, 0) ?: onSongSelected(songs.first())
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Shuffle", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            if (songs.isNotEmpty()) {
                                onPlayQueue?.invoke(songs.shuffled(), 0) ?: onSongSelected(songs.shuffled().first())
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
                            text = { Text("Change Cover Image", fontSize = 13.sp) },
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

        // Edit Playlist Dialog
        if (showEditDialog) {
            AlertDialog(
                onDismissRequest = { showEditDialog = false },
                title = { Text("Edit Playlist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editDesc,
                            onValueChange = { editDesc = it },
                            label = { Text("Description") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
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
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Hero Banner
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable(enabled = !isVirtual) {
                                coverPickerLauncher.launch("image/*")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!currentPlaylist.coverUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(currentPlaylist.coverUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (songs.isNotEmpty() && !songs.first().coverUrl.isNullOrBlank()) {
                            Image(
                                painter = rememberAsyncImagePainter(songs.first().coverUrl),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                        }

                        if (!isVirtual) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.CameraAlt,
                                    contentDescription = "Change Cover",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentPlaylist.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${songs.size} tracks • ${totalMinutes}m",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!currentPlaylist.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = currentPlaylist.description!!,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Action Buttons: Play All & Shuffle (Direct continuous queue support)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            if (songs.isNotEmpty()) {
                                onPlayQueue?.invoke(songs, 0) ?: onSongSelected(songs.first())
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Play All", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                    }

                    Button(
                        onClick = {
                            if (songs.isNotEmpty()) {
                                val shuffled = songs.shuffled()
                                onPlayQueue?.invoke(shuffled, 0) ?: onSongSelected(shuffled.first())
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        enabled = songs.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Shuffle", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            // Track List
            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else if (songs.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.MusicOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No songs in this playlist yet",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(songs, key = { idx, song -> "${song.songId}_$idx" }) { index, song ->
                    Surface(
                        onClick = {
                            onPlayQueue?.invoke(songs, index) ?: onSongSelected(song)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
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
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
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

                            Text(
                                text = formatDuration(song.durationMs),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (!isVirtual) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            database.playlistDao().removeSongFromPlaylist(currentPlaylist.playlistId, song.songId)
                                            songs = database.playlistDao().getSongsForPlaylist(currentPlaylist.playlistId)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(18.dp)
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
