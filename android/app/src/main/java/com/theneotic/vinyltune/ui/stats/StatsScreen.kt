package com.theneotic.vinyltune.ui.stats

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class StatPeriod(val title: String, val days: Int, val chipLabel: String) {
    WEEK_1("1 Week", 7, "1 week"),
    MONTH_1("1 Month", 30, "1 month"),
    MONTH_3("3 Months", 90, "3 months"),
    MONTH_6("6 Months", 180, "6 months"),
    YEAR_1("1 Year", 365, "1 year"),
    ALL_TIME("All Time", -1, "All")
}

private enum class StatRangeMode(val label: String) {
    CONTINUOUS("Continuous"),
    WEEKS("Weeks"),
    MONTHS("Months"),
    YEARS("Years")
}

private data class AlbumStat(
    val title: String,
    val artistName: String,
    val coverUrl: String?,
    val totalPlays: Int,
    val totalTimeMs: Long,
    val topSong: SongEntity
)

private val DAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val DAY_FULL_NAMES = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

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
    val baseCorner = appearance.customCornerRadiusDp.dp.coerceIn(16.dp, 28.dp)
    val artRadius = appearance.artworkShape.radius.coerceAtMost(20.dp)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMode by remember { mutableStateOf(StatRangeMode.CONTINUOUS) }
    var selectedPeriod by remember { mutableStateOf(StatPeriod.ALL_TIME) }
    var isExpanded by remember { mutableStateOf(false) }
    var showWrappedDialog by remember { mutableStateOf(false) }
    var isSharingReplay by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val surfaceBg = MaterialTheme.colorScheme.background
    val tonalCard = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
    val tonalElevated = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    val tonalSubtleOutline = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)

    // Dynamic cutoff computation respecting both mode & window
    val filteredSongs = remember(topSongs, selectedPeriod, selectedMode) {
        if (selectedPeriod == StatPeriod.ALL_TIME) {
            topSongs.sortedByDescending { it.totalPlayTimeMs.takeIf { ms -> ms > 0L } ?: (it.playCount * 180_000L) }
        } else {
            val cal = Calendar.getInstance()
            when (selectedMode) {
                StatRangeMode.CONTINUOUS -> {
                    cal.add(Calendar.DAY_OF_YEAR, -selectedPeriod.days)
                }
                StatRangeMode.WEEKS -> {
                    cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val weeksBack = (selectedPeriod.days / 7).coerceAtLeast(1) - 1
                    cal.add(Calendar.WEEK_OF_YEAR, -weeksBack)
                }
                StatRangeMode.MONTHS -> {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val monthsBack = (selectedPeriod.days / 30).coerceAtLeast(1) - 1
                    cal.add(Calendar.MONTH, -monthsBack)
                }
                StatRangeMode.YEARS -> {
                    cal.set(Calendar.DAY_OF_YEAR, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val yearsBack = (selectedPeriod.days / 365).coerceAtLeast(1) - 1
                    cal.add(Calendar.YEAR, -yearsBack)
                }
            }
            val cutoff = cal.timeInMillis
            val recent = topSongs.filter { (it.lastPlayedAt ?: 0L) >= cutoff }
            val result = if (recent.isNotEmpty()) recent else topSongs
            result.sortedByDescending { it.totalPlayTimeMs.takeIf { ms -> ms > 0L } ?: (it.playCount * 180_000L) }
        }
    }

    val periodPlayTimeMs = remember(filteredSongs, totalPlayTimeMs, selectedPeriod) {
        if (selectedPeriod == StatPeriod.ALL_TIME) {
            totalPlayTimeMs.coerceAtLeast(filteredSongs.sumOf { it.totalPlayTimeMs })
        } else {
            filteredSongs.sumOf { it.totalPlayTimeMs }.takeIf { it > 0L } ?: totalPlayTimeMs
        }
    }

    val periodPlays = remember(filteredSongs, totalPlays, selectedPeriod) {
        if (selectedPeriod == StatPeriod.ALL_TIME) {
            totalPlays.coerceAtLeast(filteredSongs.sumOf { it.playCount })
        } else {
            filteredSongs.sumOf { it.playCount }.takeIf { it > 0 } ?: totalPlays
        }
    }

    val uniqueSongsCount = filteredSongs.size

    val uniqueArtistsCount = remember(filteredSongs, topArtists, selectedPeriod) {
        val fromFiltered = filteredSongs.map { it.artistName }.filter { it.isNotBlank() }.distinct().size
        if (selectedPeriod == StatPeriod.ALL_TIME) maxOf(fromFiltered, topArtists.size) else fromFiltered
    }

    val albumStats = remember(filteredSongs) {
        filteredSongs
            .filter { !it.albumTitle.isNullOrBlank() }
            .groupBy { it.albumTitle!!.trim() }
            .map { (albumTitle, songsInAlbum) ->
                val lead = songsInAlbum.maxByOrNull { it.totalPlayTimeMs } ?: songsInAlbum.first()
                AlbumStat(
                    title = albumTitle,
                    artistName = lead.artistName,
                    coverUrl = songsInAlbum.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl,
                    totalPlays = songsInAlbum.sumOf { it.playCount },
                    totalTimeMs = songsInAlbum.sumOf { it.totalPlayTimeMs },
                    topSong = lead
                )
            }
            .sortedByDescending { it.totalTimeMs.takeIf { ms -> ms > 0L } ?: (it.totalPlays * 180_000L) }
    }

    val uniqueAlbumsCount = albumStats.size

    val effectiveTopArtists = remember(filteredSongs, topArtists) {
        val grouped = filteredSongs
            .filter { it.artistName.isNotBlank() }
            .groupBy { it.artistName.trim() }
            .map { (artist, sList) ->
                ArtistStatResult(
                    artistName = artist,
                    totalPlays = sList.sumOf { it.playCount },
                    totalTime = sList.sumOf { it.totalPlayTimeMs }
                )
            }
            .sortedByDescending { it.totalTime.takeIf { ms -> ms > 0L } ?: (it.totalPlays * 180_000L) }
        if (grouped.isNotEmpty()) grouped else topArtists
    }

    val topFiveArtists = remember(effectiveTopArtists) { effectiveTopArtists.take(5) }

    val artistCoverLookup = remember(filteredSongs) {
        filteredSongs
            .filter { it.artistName.isNotBlank() && !it.coverUrl.isNullOrBlank() }
            .groupBy { it.artistName.trim().lowercase() }
            .mapValues { (_, list) -> list.first().coverUrl }
    }

    val artistTopSongLookup = remember(filteredSongs) {
        filteredSongs
            .filter { it.artistName.isNotBlank() }
            .groupBy { it.artistName.trim().lowercase() }
            .mapValues { (_, list) -> list.first() }
    }

    // Listening by Day (Sun=0..Sat=6) from real lastPlayedAt timestamps weighted by totalPlayTimeMs
    val dayOfWeekMs = remember(filteredSongs) {
        val buckets = LongArray(7)
        val cal = Calendar.getInstance()
        filteredSongs.forEach { song ->
            val ts = song.lastPlayedAt ?: return@forEach
            if (ts <= 0L) return@forEach
            cal.timeInMillis = ts
            val dayIdx = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
            val weight = song.totalPlayTimeMs.takeIf { it > 0L } ?: song.durationMs.takeIf { it > 0L } ?: 180_000L
            buckets[dayIdx] += weight
        }
        buckets.toList()
    }

    // Listening by Hour (0..23) from real lastPlayedAt timestamps weighted by totalPlayTimeMs
    val hourOfDayMs = remember(filteredSongs) {
        val buckets = LongArray(24)
        val cal = Calendar.getInstance()
        filteredSongs.forEach { song ->
            val ts = song.lastPlayedAt ?: return@forEach
            if (ts <= 0L) return@forEach
            cal.timeInMillis = ts
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            val weight = song.totalPlayTimeMs.takeIf { it > 0L } ?: song.durationMs.takeIf { it > 0L } ?: 180_000L
            buckets[hour] += weight
        }
        buckets.toList()
    }

    val mostActiveDayIdx = remember(dayOfWeekMs) {
        val maxVal = dayOfWeekMs.maxOrNull() ?: 0L
        if (maxVal > 0L) dayOfWeekMs.indexOf(maxVal) else -1
    }

    val mostActiveHour = remember(hourOfDayMs) {
        val maxVal = hourOfDayMs.maxOrNull() ?: 0L
        if (maxVal > 0L) hourOfDayMs.indexOf(maxVal) else -1
    }

    val rangeSubtitle = remember(selectedMode, selectedPeriod) {
        val windowText = if (selectedPeriod == StatPeriod.ALL_TIME) "All time" else selectedPeriod.chipLabel
        "${selectedMode.label} • $windowText"
    }

    val heroMinutesTarget = remember(periodPlayTimeMs) {
        (periodPlayTimeMs / 60_000L).toInt().coerceAtLeast(0)
    }

    val topOneSong = filteredSongs.firstOrNull()
    val topOneArtist = effectiveTopArtists.firstOrNull()
    val podiumSongs = remember(filteredSongs) { filteredSongs.take(3) }
    val remainingSongs = remember(filteredSongs, isExpanded) {
        val rest = filteredSongs.drop(3)
        if (isExpanded) rest else rest.take(7)
    }
    val maxSongTimeMs = remember(filteredSongs) {
        filteredSongs.maxOfOrNull { it.totalPlayTimeMs }?.coerceAtLeast(1L) ?: 1L
    }

    val chartPalette = remember(primary) {
        listOf(
            primary,
            Color(0xFF56B4D3),
            Color(0xFF9D7FE8),
            Color(0xFFE6A15C),
            Color(0xFF4FB0A0)
        )
    }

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
        val rankedArtists = topFiveArtists.map { a ->
            RankedEntry(
                title = a.artistName,
                subtitle = null,
                artworkUrl = artistCoverLookup[a.artistName.trim().lowercase()],
                browseId = null,
                ms = a.totalTime,
                plays = a.totalPlays
            )
        }
        val rankedAlbums = albumStats.take(5).map { a ->
            RankedEntry(
                title = a.title,
                subtitle = a.artistName,
                artworkUrl = a.coverUrl,
                browseId = a.topSong.albumId,
                ms = a.totalTimeMs,
                plays = a.totalPlays
            )
        }

        val summary = ReplaySummary(
            period = replayPeriod,
            label = selectedPeriod.title,
            totalMs = periodPlayTimeMs,
            totalPlays = periodPlays,
            songs = rankedSongs,
            artists = rankedArtists,
            albums = rankedAlbums,
            genres = emptyList(),
            hourOfDay = hourOfDayMs,
            busiestDay = if (mostActiveDayIdx >= 0) DAY_FULL_NAMES[mostActiveDayIdx] else null,
            busiestDayMs = if (mostActiveDayIdx >= 0) dayOfWeekMs[mostActiveDayIdx] else 0L,
            distinctSongs = uniqueSongsCount,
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceBg),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Header
        item(key = "stats_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stats",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = rangeSubtitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showWrappedDialog = true },
                        shape = CircleShape,
                        color = primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.28f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open Replay",
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenAccountSync,
                        shape = CircleShape,
                        color = tonalCard,
                        border = BorderStroke(1.dp, tonalSubtleOutline),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = "Sync stats",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 2-Row Time Range Selector Card
        item(key = "stats_range_selector") {
            Surface(
                shape = RoundedCornerShape(baseCorner),
                color = tonalCard,
                border = BorderStroke(1.dp, tonalSubtleOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Mode row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(
                            items = StatRangeMode.entries,
                            key = { _, mode -> "mode_${mode.name}" }
                        ) { _, mode ->
                            val isSelected = selectedMode == mode
                            Surface(
                                onClick = { selectedMode = mode },
                                shape = CircleShape,
                                color = if (isSelected) primary else Color.Transparent,
                                border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))

                    // Window row
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(
                            items = StatPeriod.entries,
                            key = { _, period -> "period_${period.name}" }
                        ) { _, period ->
                            val isSelected = selectedPeriod == period
                            Surface(
                                onClick = { selectedPeriod = period },
                                shape = CircleShape,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
                                } else {
                                    Color.Transparent
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
                                } else null
                            ) {
                                Text(
                                    text = period.chipLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Hero Total Time Listened Card
        item(key = "stats_hero_time") {
            HeroListeningTimeCard(
                totalMinutes = heroMinutesTarget,
                totalTimeMs = periodPlayTimeMs,
                rangeBadge = if (selectedPeriod == StatPeriod.ALL_TIME) "All time" else selectedPeriod.chipLabel,
                primary = primary,
                containerColor = tonalElevated,
                borderColor = tonalSubtleOutline,
                cornerRadius = baseCorner + 4.dp
            )
        }

        // 4. 2x2 Metric Grid
        item(key = "stats_metric_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTonalTile(
                        icon = Icons.Rounded.PlayArrow,
                        accent = primary,
                        value = formatNumberWithCommas(periodPlays),
                        label = "Total Plays",
                        containerColor = tonalCard,
                        borderColor = tonalSubtleOutline,
                        cornerRadius = baseCorner,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTonalTile(
                        icon = Icons.Rounded.MusicNote,
                        accent = Color(0xFF56B4D3),
                        value = formatNumberWithCommas(uniqueSongsCount),
                        label = "Unique Songs",
                        containerColor = tonalCard,
                        borderColor = tonalSubtleOutline,
                        cornerRadius = baseCorner,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTonalTile(
                        icon = Icons.Rounded.Person,
                        accent = Color(0xFF9D7FE8),
                        value = formatNumberWithCommas(uniqueArtistsCount),
                        label = "Unique Artists",
                        containerColor = tonalCard,
                        borderColor = tonalSubtleOutline,
                        cornerRadius = baseCorner,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTonalTile(
                        icon = Icons.Rounded.Album,
                        accent = Color(0xFFE6A15C),
                        value = formatNumberWithCommas(uniqueAlbumsCount),
                        label = "Unique Albums",
                        containerColor = tonalCard,
                        borderColor = tonalSubtleOutline,
                        cornerRadius = baseCorner,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. Favourite Artist & Favourite Song Hero Cards
        if (topOneArtist != null) {
            item(key = "stats_fav_artist") {
                val topArtistSong = artistTopSongLookup[topOneArtist.artistName.trim().lowercase()]
                FavouriteHeroCard(
                    eyebrow = "FAVOURITE ARTIST",
                    title = topOneArtist.artistName,
                    subtitle = "${topOneArtist.totalPlays} plays • ${formatCompactDuration(topOneArtist.totalTime)}",
                    imageUrl = artistCoverLookup[topOneArtist.artistName.trim().lowercase()],
                    monogram = topOneArtist.artistName.take(1).uppercase(),
                    isCircularArt = true,
                    accent = Color(0xFF9D7FE8),
                    containerColor = tonalCard,
                    borderColor = tonalSubtleOutline,
                    cornerRadius = baseCorner,
                    onPlayClick = topArtistSong?.let { song -> { onSongSelected(song) } }
                )
            }
        }

        if (topOneSong != null) {
            item(key = "stats_fav_song") {
                FavouriteHeroCard(
                    eyebrow = "FAVOURITE SONG",
                    title = topOneSong.title,
                    subtitle = "${topOneSong.artistName} • ${topOneSong.playCount} plays • ${formatCompactDuration(topOneSong.totalPlayTimeMs)}",
                    imageUrl = topOneSong.coverUrl,
                    monogram = "♪",
                    isCircularArt = false,
                    accent = primary,
                    containerColor = tonalCard,
                    borderColor = tonalSubtleOutline,
                    cornerRadius = baseCorner,
                    onPlayClick = { onSongSelected(topOneSong) }
                )
            }
        }

        // 6. Artist Breakdown Card
        if (topFiveArtists.isNotEmpty()) {
            item(key = "stats_artist_breakdown") {
                ArtistBreakdownCard(
                    artists = topFiveArtists,
                    palette = chartPalette,
                    containerColor = tonalCard,
                    borderColor = tonalSubtleOutline,
                    cornerRadius = baseCorner,
                    onArtistClick = { artist ->
                        artistTopSongLookup[artist.artistName.trim().lowercase()]?.let(onSongSelected)
                    }
                )
            }
        }

        // 7. Listening by Day Card
        item(key = "stats_listening_by_day") {
            ListeningByDayCard(
                dayOfWeekMs = dayOfWeekMs,
                mostActiveDayIdx = mostActiveDayIdx,
                primary = primary,
                containerColor = tonalCard,
                borderColor = tonalSubtleOutline,
                cornerRadius = baseCorner
            )
        }

        // 8. Listening by Hour Card (24-spoke radial clock ring heatmap)
        item(key = "stats_listening_by_hour") {
            ListeningByHourRadialCard(
                hourOfDayMs = hourOfDayMs,
                mostActiveHour = mostActiveHour,
                fallbackTotalMs = periodPlayTimeMs,
                primary = primary,
                containerColor = tonalCard,
                borderColor = tonalSubtleOutline,
                cornerRadius = baseCorner
            )
        }

        // 9. Vinyltune Replay / Wrapped Card (preserved hook + Share Replay Card)
        item(key = "stats_replay_card") {
            Surface(
                shape = RoundedCornerShape(baseCorner),
                color = tonalCard,
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(
                        listOf(primary.copy(alpha = 0.42f), Color(0xFF56B4D3).copy(alpha = 0.35f))
                    )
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
                                text = "VINYLTUNE REPLAY",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.8.sp,
                                color = primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Your Musical Year in Review",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Open recap slides or share a poster card",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = "View Replay",
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { shareReplayCard() },
                        enabled = !isSharingReplay,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSharingReplay) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSharingReplay) "Rendering card..." else "Share Replay Card",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }
                }
            }
        }

        // 10. Top Songs Header
        item(key = "stats_top_songs_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 2.dp, end = 2.dp),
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
                        text = "${filteredSongs.size} tracks in range",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (filteredSongs.isNotEmpty() && onShuffleTopSongs != null) {
                    Surface(
                        onClick = { onShuffleTopSongs(filteredSongs) },
                        shape = CircleShape,
                        color = tonalCard,
                        border = BorderStroke(1.dp, tonalSubtleOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle top songs",
                                tint = primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Shuffle",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        if (filteredSongs.isEmpty()) {
            item(key = "stats_songs_empty") {
                Surface(
                    shape = RoundedCornerShape(baseCorner),
                    color = tonalCard,
                    border = BorderStroke(1.dp, tonalSubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No listening stats yet",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Your most played songs, artists, and hourly trends will appear here.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Top Songs #1 / #2 / #3 Podium
            item(key = "stats_songs_podium") {
                TopSongsPodium(
                    songs = podiumSongs,
                    primary = primary,
                    containerColor = tonalCard,
                    borderColor = tonalSubtleOutline,
                    artRadius = artRadius,
                    onSongSelected = onSongSelected
                )
            }

            // Ranked rows (#4, #5, ...) with proportional duration bars
            if (remainingSongs.isNotEmpty()) {
                itemsIndexed(
                    items = remainingSongs,
                    key = { _, song -> "ranked_song_${song.songId}" }
                ) { offset, song ->
                    val rank = offset + 4
                    val fraction = (song.totalPlayTimeMs.toFloat() / maxSongTimeMs.toFloat()).coerceIn(0.05f, 1f)
                    RankedSongRow(
                        rank = rank,
                        song = song,
                        progress = fraction,
                        primary = primary,
                        containerColor = tonalCard,
                        borderColor = tonalSubtleOutline,
                        artRadius = artRadius.coerceAtMost(12.dp),
                        onClick = { onSongSelected(song) }
                    )
                }
            }

            // Show all / Show less toggle
            if (filteredSongs.size > 10) {
                item(key = "stats_songs_expand") {
                    Surface(
                        onClick = { isExpanded = !isExpanded },
                        shape = CircleShape,
                        color = tonalCard,
                        border = BorderStroke(1.dp, tonalSubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isExpanded) "Show less" else "Show all ${filteredSongs.size} songs",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary
                            )
                        }
                    }
                }
            }
        }

        // 11. Top Artists horizontal carousel
        if (effectiveTopArtists.isNotEmpty()) {
            item(key = "stats_top_artists_carousel") {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Top Artists",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(
                            items = effectiveTopArtists.take(15),
                            key = { idx, artist -> "artist_card_${idx}_${artist.artistName}" }
                        ) { index, artist ->
                            val coverUrl = artistCoverLookup[artist.artistName.trim().lowercase()]
                            val artistTopSong = artistTopSongLookup[artist.artistName.trim().lowercase()]
                            ArtistRankCard(
                                rank = index + 1,
                                artist = artist,
                                coverUrl = coverUrl,
                                primary = primary,
                                containerColor = tonalCard,
                                borderColor = tonalSubtleOutline,
                                cornerRadius = baseCorner,
                                onClick = { artistTopSong?.let(onSongSelected) }
                            )
                        }
                    }
                }
            }
        }

        // 12. Top Albums horizontal carousel
        if (albumStats.isNotEmpty()) {
            item(key = "stats_top_albums_carousel") {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Top Albums",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(
                            items = albumStats.take(15),
                            key = { idx, album -> "album_card_${idx}_${album.title}_${album.artistName}" }
                        ) { index, album ->
                            AlbumRankCard(
                                rank = index + 1,
                                album = album,
                                primary = primary,
                                containerColor = tonalCard,
                                borderColor = tonalSubtleOutline,
                                cornerRadius = baseCorner,
                                artRadius = artRadius,
                                onClick = { onSongSelected(album.topSong) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWrappedDialog) {
        YearInMusicDialog(
            totalPlayTimeMs = periodPlayTimeMs,
            totalPlays = periodPlays,
            topArtists = topFiveArtists,
            topSongs = filteredSongs,
            onDismiss = { showWrappedDialog = false }
        )
    }
}

@Composable
private fun HeroListeningTimeCard(
    totalMinutes: Int,
    totalTimeMs: Long,
    rangeBadge: String,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp
) {
    val animatedMinutes by animateIntAsState(
        targetValue = totalMinutes,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "hero_minutes"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor)
    ) {
        // Subtle organic tonal blob backdrop
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.18f),
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.88f, size.height * 0.18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF56B4D3).copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.92f),
                    radius = size.width * 0.48f
                ),
                radius = size.width * 0.48f,
                center = Offset(size.width * 0.12f, size.height * 0.92f)
            )
        }

        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Time listened",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = CircleShape,
                        color = primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = rangeBadge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatNumberWithCommas(animatedMinutes),
                        fontSize = 52.sp,
                        lineHeight = 54.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.6).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "min",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Text(
                    text = formatDaysHoursMinutes(totalTimeMs),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun MetricTonalTile(
    icon: ImageVector,
    accent: Color,
    value: String,
    label: String,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FavouriteHeroCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    monogram: String,
    isCircularArt: Boolean,
    accent: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    onPlayClick: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onPlayClick != null) it.clickable { onPlayClick() } else it }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(if (isCircularArt) CircleShape else RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(imageUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = monogram,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = eyebrow,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = accent
                )
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onPlayClick != null) {
                Surface(
                    onClick = onPlayClick,
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play $title",
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistBreakdownCard(
    artists: List<ArtistStatResult>,
    palette: List<Color>,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    onArtistClick: (ArtistStatResult) -> Unit
) {
    val totalWeightValue = artists.sumOf {
        it.totalTime.takeIf { ms -> ms > 0L } ?: (it.totalPlays * 180_000L)
    }.coerceAtLeast(1L)

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Artist Breakdown",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                ) {
                    Text(
                        text = "Top ${artists.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            // Horizontal proportional stacked pill bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                artists.forEachIndexed { idx, artist ->
                    val artistWeight = artist.totalTime.takeIf { it > 0L } ?: (artist.totalPlays * 180_000L)
                    val fraction = (artistWeight.toFloat() / totalWeightValue.toFloat()).coerceAtLeast(0.04f)
                    val color = palette[idx % palette.size]
                    Box(
                        modifier = Modifier
                            .weight(fraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            // Ranked percentage rows
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                artists.forEachIndexed { idx, artist ->
                    val artistWeight = artist.totalTime.takeIf { it > 0L } ?: (artist.totalPlays * 180_000L)
                    val percent = ((artistWeight.toFloat() / totalWeightValue.toFloat()) * 100f).roundToInt()
                    val color = palette[idx % palette.size]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onArtistClick(artist) }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(
                                text = artist.artistName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatCompactDuration(artist.totalTime),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = "$percent%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.widthIn(min = 34.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningByDayCard(
    dayOfWeekMs: List<Long>,
    mostActiveDayIdx: Int,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp
) {
    val maxDayMs = dayOfWeekMs.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val hasData = mostActiveDayIdx >= 0

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Listening by Day",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = if (hasData) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                ) {
                    Text(
                        text = if (hasData) "Most active: ${DAY_FULL_NAMES[mostActiveDayIdx]}" else "No day data yet",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasData) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                DAY_LABELS.forEachIndexed { idx, label ->
                    val valueMs = dayOfWeekMs.getOrElse(idx) { 0L }
                    val ratio = if (hasData) (valueMs.toFloat() / maxDayMs.toFloat()).coerceIn(0f, 1f) else 0f
                    val isPeak = hasData && idx == mostActiveDayIdx
                    val barHeight = (104f * ratio).coerceAtLeast(8f).dp

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier.height(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPeak) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Most active day",
                                    tint = primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(104.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(barHeight)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isPeak -> primary
                                            valueMs > 0L -> primary.copy(alpha = 0.36f + ratio * 0.32f)
                                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        }
                                    )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                            color = if (isPeak) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningByHourRadialCard(
    hourOfDayMs: List<Long>,
    mostActiveHour: Int,
    fallbackTotalMs: Long,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp
) {
    val hasData = mostActiveHour >= 0
    val maxHourMs = hourOfDayMs.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val centerLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val centerValueColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

    val displayHour = if (hasData) "%02d:00".format(mostActiveHour) else "--:--"
    val displayDuration = if (hasData) {
        formatCompactDuration(hourOfDayMs[mostActiveHour])
    } else {
        formatCompactDuration(fallbackTotalMs)
    }

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Listening by Hour",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "24h clock",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
                contentAlignment = Alignment.Center
            ) {
                // Cardinal clock labels
                Text(
                    text = "00:00",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = centerLabelColor,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                Text(
                    text = "12:00",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = centerLabelColor,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
                Text(
                    text = "18:00",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = centerLabelColor,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                )
                Text(
                    text = "06:00",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = centerLabelColor,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                )

                // 24-spoke radial heatmap Canvas
                Canvas(modifier = Modifier.size(206.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val innerRadius = size.minDimension * 0.30f
                    val maxSpokeLength = size.minDimension * 0.19f
                    val spokeWidth = 7.dp.toPx()

                    for (hour in 0 until 24) {
                        val valueMs = hourOfDayMs.getOrElse(hour) { 0L }
                        val normalized = if (hasData && valueMs > 0L) {
                            (valueMs.toFloat() / maxHourMs.toFloat()).coerceIn(0.12f, 1f)
                        } else {
                            0f
                        }
                        val angleRad = ((hour * 15f) - 90f) * (PI / 180.0)
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()

                        val start = Offset(
                            x = center.x + innerRadius * cosA,
                            y = center.y + innerRadius * sinA
                        )
                        val fullEnd = Offset(
                            x = center.x + (innerRadius + maxSpokeLength) * cosA,
                            y = center.y + (innerRadius + maxSpokeLength) * sinA
                        )

                        // Background track spoke
                        drawLine(
                            color = trackColor,
                            start = start,
                            end = fullEnd,
                            strokeWidth = spokeWidth,
                            cap = StrokeCap.Round
                        )

                        // Active value spoke
                        if (normalized > 0f) {
                            val activeEnd = Offset(
                                x = center.x + (innerRadius + maxSpokeLength * normalized) * cosA,
                                y = center.y + (innerRadius + maxSpokeLength * normalized) * sinA
                            )
                            val isPeak = hour == mostActiveHour
                            drawLine(
                                color = if (isPeak) primary else primary.copy(alpha = 0.28f + normalized * 0.62f),
                                start = start,
                                end = activeEnd,
                                strokeWidth = spokeWidth,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                // Centered summary inside ring
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Most active",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = centerLabelColor
                    )
                    Text(
                        text = displayHour,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hasData) primary else centerValueColor,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = displayDuration,
                        fontSize = 11.sp,
                        color = centerLabelColor,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
private fun TopSongsPodium(
    songs: List<SongEntity>,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    artRadius: Dp,
    onSongSelected: (SongEntity) -> Unit
) {
    val first = songs.getOrNull(0)
    val second = songs.getOrNull(1)
    val third = songs.getOrNull(2)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        if (second != null) {
            PodiumSongCard(
                rank = 2,
                song = second,
                accent = Color(0xFFB8C0CC),
                containerColor = containerColor,
                borderColor = borderColor,
                artRadius = artRadius,
                artSize = 68.dp,
                onClick = { onSongSelected(second) },
                modifier = Modifier.weight(1f)
            )
        }
        if (first != null) {
            PodiumSongCard(
                rank = 1,
                song = first,
                accent = primary,
                containerColor = containerColor,
                borderColor = primary.copy(alpha = 0.35f),
                artRadius = artRadius,
                artSize = 84.dp,
                onClick = { onSongSelected(first) },
                modifier = Modifier.weight(1.14f)
            )
        }
        if (third != null) {
            PodiumSongCard(
                rank = 3,
                song = third,
                accent = Color(0xFFCD9B6A),
                containerColor = containerColor,
                borderColor = borderColor,
                artRadius = artRadius,
                artSize = 64.dp,
                onClick = { onSongSelected(third) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PodiumSongCard(
    rank: Int,
    song: SongEntity,
    accent: Color,
    containerColor: Color,
    borderColor: Color,
    artRadius: Dp,
    artSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "#$rank",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(artSize)
                    .clip(RoundedCornerShape(artRadius.coerceAtMost(16.dp)))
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
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = song.title,
                    fontSize = if (rank == 1) 13.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = song.artistName,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${song.playCount} plays",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun RankedSongRow(
    rank: Int,
    song: SongEntity,
    progress: Float,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    artRadius: Dp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#$rank",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(34.dp),
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(artRadius))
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
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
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
                        text = "${song.artistName} • ${song.playCount} plays",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = formatCompactDuration(song.totalPlayTimeMs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            // Proportional listening duration bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.65f))
                )
            }
        }
    }
}

@Composable
private fun ArtistRankCard(
    rank: Int,
    artist: ArtistStatResult,
    coverUrl: String?,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .width(136.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!coverUrl.isNullOrBlank()) {
                        Image(
                            painter = rememberAsyncImagePainter(coverUrl),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = artist.artistName.take(1).uppercase(),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (rank == 1) primary else MaterialTheme.colorScheme.surface,
                    border = if (rank == 1) null else BorderStroke(1.dp, borderColor),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = artist.artistName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${artist.totalPlays} plays • ${formatCompactDuration(artist.totalTime)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AlbumRankCard(
    rank: Int,
    album: AlbumStat,
    primary: Color,
    containerColor: Color,
    borderColor: Color,
    cornerRadius: Dp,
    artRadius: Dp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .width(142.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(artRadius.coerceAtMost(14.dp)))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (!album.coverUrl.isNullOrBlank()) {
                    Image(
                        painter = rememberAsyncImagePainter(album.coverUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (rank == 1) primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = album.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.artistName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${album.totalPlays} plays • ${formatCompactDuration(album.totalTimeMs)}",
                    fontSize = 10.sp,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatNumberWithCommas(value: Int): String {
    return "%,d".format(value)
}

private fun formatDaysHoursMinutes(ms: Long): String {
    if (ms <= 0L) return "0m listened"
    val totalMinutes = ms / 60_000L
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return when {
        days > 0L -> "${days}d ${hours}h ${minutes}m"
        hours > 0L -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

private fun formatCompactDuration(ms: Long): String {
    if (ms <= 0L) return "0m"
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        totalMinutes > 0L -> "${totalMinutes}m"
        else -> "${(ms / 1000L).coerceAtLeast(1L)}s"
    }
}
