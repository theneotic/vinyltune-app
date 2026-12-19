package com.theneotic.vinyltune.ui.stats

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.compose.rememberAsyncImagePainter
import com.theneotic.vinyltune.core.database.dao.ArtistStatResult
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.stats.RankedEntry
import com.theneotic.vinyltune.data.stats.RankedSong
import com.theneotic.vinyltune.data.stats.ReplayPeriod
import com.theneotic.vinyltune.data.stats.ReplaySummary
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class StatPeriod(val title: String, val days: Int) {
    WEEK_1("1 Week", 7),
    MONTH_1("1 Month", 30),
    MONTH_3("3 Months", 90),
    MONTH_6("6 Months", 180),
    YEAR_1("1 Year", 365),
    ALL_TIME("All Time", -1)
}

@Composable
fun StatsScreen(
    totalPlayTimeMs: Long,
    totalPlays: Int,
    topArtists: List<ArtistStatResult>,
    topSongs: List<SongEntity>,
    onSongSelected: (SongEntity) -> Unit,
    onOpenAccountSync: () -> Unit,
    onShuffleTopSongs: ((List<SongEntity>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val cardRadius = appearance.customCornerRadiusDp.dp
    val artRadius = appearance.artworkShape.radius.coerceAtMost(24.dp)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedPeriod by remember { mutableStateOf(StatPeriod.ALL_TIME) }
    var isExpanded by remember { mutableStateOf(false) }
    var showWrappedDialog by remember { mutableStateOf(false) }
    var isSharingReplay by remember { mutableStateOf(false) }

    // Period filtering calculation
    val filteredSongs = remember(topSongs, selectedPeriod) {
        if (selectedPeriod == StatPeriod.ALL_TIME) {
            topSongs
        } else {
            val cutoff = System.currentTimeMillis() - (selectedPeriod.days.toLong() * 24 * 3600 * 1000L)
            val recent = topSongs.filter { (it.lastPlayedAt ?: 0L) >= cutoff }
            if (recent.isNotEmpty()) recent else topSongs
        }
    }

    val periodPlayTimeMs = remember(filteredSongs, totalPlayTimeMs, selectedPeriod) {
        if (selectedPeriod == StatPeriod.ALL_TIME) totalPlayTimeMs
        else filteredSongs.sumOf { it.totalPlayTimeMs }.takeIf { it > 0 } ?: totalPlayTimeMs
    }

    val periodPlays = remember(filteredSongs, totalPlays, selectedPeriod) {
        if (selectedPeriod == StatPeriod.ALL_TIME) totalPlays
        else filteredSongs.sumOf { it.playCount }.takeIf { it > 0 } ?: totalPlays
    }

    val totalHours = periodPlayTimeMs / (1000 * 60 * 60)
    val totalMinutes = (periodPlayTimeMs / (1000 * 60)) % 60

    val uniqueArtistsCount = remember(filteredSongs, topArtists) {
        filteredSongs.map { it.artistName }.filter { it.isNotBlank() }.distinct().size.coerceAtLeast(topArtists.size)
    }

    val uniqueAlbumsCount = remember(filteredSongs) {
        filteredSongs.mapNotNull { it.albumTitle }.filter { it.isNotBlank() }.distinct().size
    }

    val effectiveTopArtists = remember(filteredSongs, topArtists) {
        val grouped = filteredSongs.groupBy { it.artistName }
            .filter { it.key.isNotBlank() }
            .map { (artist, sList) ->
                ArtistStatResult(
                    artistName = artist,
                    totalPlays = sList.sumOf { it.playCount },
                    totalTime = sList.sumOf { it.totalPlayTimeMs }
                )
            }.sortedByDescending { it.totalPlays }
        if (grouped.isNotEmpty()) grouped.take(5) else topArtists
    }

    fun makeTimeString(duration: Long?): String {
        if (duration == null || duration <= 0) return "0s"
        var sec = duration / 1000
        val day = sec / 86400
        sec %= 86400
        val hour = sec / 3600
        sec %= 3600
        val minute = sec / 60
        sec %= 60

        return when {
            day > 0 -> "%dd %dh %dm %ds".format(day, hour, minute, sec)
            hour > 0 -> "%dh %dm %ds".format(hour, minute, sec)
            minute > 0 -> "%dm %ds".format(minute, sec)
            else -> "%ds".format(sec)
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%02d:%02d".format(min, sec)
    }

    val displayedSongs = if (isExpanded) filteredSongs else filteredSongs.take(10)
    val topOneSong = filteredSongs.firstOrNull()
    val topOneArtist = effectiveTopArtists.firstOrNull()

    fun shareReplayCard() {
        if (isSharingReplay) return
        isSharingReplay = true
        val replayPeriod = when (selectedPeriod) {
            StatPeriod.WEEK_1 -> ReplayPeriod.THIS_WEEK
            StatPeriod.MONTH_1, StatPeriod.MONTH_3, StatPeriod.MONTH_6 -> ReplayPeriod.THIS_MONTH
            StatPeriod.YEAR_1 -> ReplayPeriod.THIS_YEAR
            StatPeriod.ALL_TIME -> ReplayPeriod.ALL_TIME
        }
        val rankedSongs = filteredSongs.take(5).map { s ->
            RankedSong(
                song = Song(
                    videoId = s.songId,
                    title = s.title,
                    artist = s.artistName,
                    thumbnailUrl = s.coverUrl,
                    artistId = s.artistId,
                    albumId = s.albumId,
                    albumName = s.albumTitle
                ),
                ms = s.totalPlayTimeMs,
                plays = s.playCount
            )
        }
        val rankedArtists = effectiveTopArtists.take(5).map { a ->
            RankedEntry(
                title = a.artistName,
                subtitle = null,
                artworkUrl = filteredSongs.firstOrNull {
                    it.artistName.equals(a.artistName, ignoreCase = true) && !it.coverUrl.isNullOrBlank()
                }?.coverUrl,
                browseId = null,
                ms = a.totalTime,
                plays = a.totalPlays
            )
        }
        val rankedAlbums = filteredSongs
            .filter { !it.albumTitle.isNullOrBlank() }
            .groupBy { it.albumTitle!! }
            .map { (album, albumSongs) ->
                RankedEntry(
                    title = album,
                    subtitle = albumSongs.firstOrNull()?.artistName,
                    artworkUrl = albumSongs.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl,
                    browseId = albumSongs.firstOrNull()?.albumId,
                    ms = albumSongs.sumOf { it.totalPlayTimeMs },
                    plays = albumSongs.sumOf { it.playCount }
                )
            }
            .sortedByDescending { it.ms }
            .take(5)

        val summary = ReplaySummary(
            period = replayPeriod,
            label = selectedPeriod.title,
            totalMs = periodPlayTimeMs,
            totalPlays = periodPlays,
            songs = rankedSongs,
            artists = rankedArtists,
            albums = rankedAlbums,
            genres = emptyList(),
            hourOfDay = List(24) { 0L },
            busiestDay = null,
            busiestDayMs = 0L,
            distinctSongs = filteredSongs.size,
            distinctArtists = uniqueArtistsCount,
            distinctAlbums = uniqueAlbumsCount,
            since = null
        )

        scope.launch {
            runCatching {
                val bitmap = renderReplayPoster(
                    context = context,
                    summary = summary,
                    holder = "",
                    memberSince = null
                )
                val uri = try {
                    withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "shared_replay").apply { mkdirs() }
                        val file = File(dir, "vinyltune_replay.png")
                        FileOutputStream(file).use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    }
                } finally {
                    bitmap.recycle()
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Replay Card"))
            }.onFailure {
                Toast.makeText(context, "Unable to share replay card", Toast.LENGTH_SHORT).show()
            }
            isSharingReplay = false
        }
    }

    // Chart palette colors for artist breakdown
    val chartPalette = listOf(
        MaterialTheme.colorScheme.primary,
        Color(0xFF26C6DA), // Cyan
        Color(0xFFAB47BC), // Purple
        Color(0xFFFFA726), // Amber
        Color(0xFF26A69A)  // Teal
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Header with Sync
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Stats",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Detailed listening trends & turntable history",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showWrappedDialog = true }) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Replay", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    IconButton(
                        onClick = onOpenAccountSync,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = "Sync", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 2. Period Filter Chips Row (ArchiveTune Style)
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(StatPeriod.values()) { period ->
                    val isSelected = selectedPeriod == period
                    Surface(
                        onClick = { selectedPeriod = period },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = period.title,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 3. Metrics Summary Grid (4 Cards: Time, Plays, Artists, Albums)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Time on Turntable
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = makeTimeString(periodPlayTimeMs),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Listening Time",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Total Plays
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF26C6DA).copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = Color(0xFF26C6DA), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$periodPlays",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tracks Spun",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Unique Artists
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFAB47BC).copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color(0xFFAB47BC), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$uniqueArtistsCount",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Artists Explored",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Unique Albums
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFA726).copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.Album, contentDescription = null, tint = Color(0xFFFFA726), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$uniqueAlbumsCount",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Albums in Heavy Rotation",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 4. Artist Distribution Breakdown Bar Chart (Signature ArchiveTune)
        if (effectiveTopArtists.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Artist Breakdown",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Top ${effectiveTopArtists.size}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        val totalArtistPlays = effectiveTopArtists.sumOf { it.totalPlays }.coerceAtLeast(1)

                        // Segmented proportional bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            effectiveTopArtists.forEachIndexed { idx, artist ->
                                val weight = (artist.totalPlays.toFloat() / totalArtistPlays).coerceAtLeast(0.04f)
                                val color = chartPalette[idx % chartPalette.size]
                                Box(
                                    modifier = Modifier
                                        .weight(weight)
                                        .fillMaxHeight()
                                        .background(color)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Artist Legend Chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            effectiveTopArtists.forEachIndexed { idx, artist ->
                                val percent = ((artist.totalPlays.toFloat() / totalArtistPlays) * 100).toInt()
                                val color = chartPalette[idx % chartPalette.size]
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = artist.artistName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "$percent% • ${artist.totalPlays} plays",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Spotlight Cards (#1 Song & #1 Artist)
        if (topOneSong != null || topOneArtist != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Top Song Spotlight
                    if (topOneSong != null) {
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSongSelected(topOneSong) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("#1 TOP TRACK", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!topOneSong.coverUrl.isNullOrBlank()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(topOneSong.coverUrl),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = topOneSong.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${topOneSong.playCount} spins",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Top Artist Spotlight
                    if (topOneArtist != null) {
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFAB47BC).copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFAB47BC).copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("#1 TOP ARTIST", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFAB47BC))
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = topOneArtist.artistName.take(1).uppercase(),
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFAB47BC)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = topOneArtist.artistName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${topOneArtist.totalPlays} plays",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Year in Music / Vinyltune Wrapped Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, Color(0xFF26C6DA)))
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showWrappedDialog = true }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "✨ VINYLTUNE WRAPPED",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Your Musical Year on the Turntable",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tap to view your personalized recap & story slides",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ArrowForward,
                            contentDescription = "View Wrapped",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = { shareReplayCard() },
                        enabled = !isSharingReplay,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSharingReplay) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSharingReplay) "Rendering Card..." else "Share Replay Card",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 7. Top Songs Header with Shuffle Action
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Top Songs",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredSongs.size} tracks recorded",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (filteredSongs.isNotEmpty() && onShuffleTopSongs != null) {
                    Button(
                        onClick = { onShuffleTopSongs(filteredSongs) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 8. Ranked Top Songs List (1 to 50)
        if (filteredSongs.isEmpty()) {
            item {
                Text(
                    text = "Most played songs will be ranked here after you spin records.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            itemsIndexed(displayedSongs) { index, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onSongSelected(song) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp)
                    )

                    Box(
                        modifier = Modifier
                            .size(46.dp)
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

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${song.artistName} • ${song.playCount} plays (${formatDuration(song.totalPlayTimeMs)})",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { onSongSelected(song) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Expand / Collapse Button
            if (filteredSongs.size > 10) {
                item {
                    TextButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isExpanded) "Show less" else "Show all ${filteredSongs.size} songs",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

    if (showWrappedDialog) {
        YearInMusicDialog(
            totalPlayTimeMs = periodPlayTimeMs,
            totalPlays = periodPlays,
            topArtists = effectiveTopArtists,
            topSongs = filteredSongs,
            onDismiss = { showWrappedDialog = false }
        )
    }
}
