package com.theneotic.vinyltune.ui.explore

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.remote.online.MoodAndGenreItem
import com.theneotic.vinyltune.data.remote.online.OnlineMusicRepository
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.delay

enum class ExploreSearchFilter(val label: String) {
    ALL("All Results"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    YOUTUBE_STREAM("YouTube Stream"),
    LIBRARY("Library")
}

data class GenreCard(val name: String, val startColor: Color, val endColor: Color)

@Composable
fun ExploreScreen(
    songs: List<SongEntity>,
    activeAccount: YouTubeAccountEntity? = null,
    onSongSelected: (SongEntity) -> Unit,
    onPlayQueue: ((List<SongEntity>, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val appearance = LocalAppearance.current

    val onlineRepo = remember { OnlineMusicRepository(context) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var onlineResults by remember { mutableStateOf<List<SongEntity>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf<MoodAndGenreItem?>(null) }
    var moodAndGenres by remember { mutableStateOf<List<MoodAndGenreItem>>(emptyList()) }
    var isLoadingCategories by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        isLoadingCategories = true
        moodAndGenres = onlineRepo.fetchMoodAndGenres(activeAccount?.cookie)
        isLoadingCategories = false
    }

    if (selectedCategory != null) {
        BrowseCategoryScreen(
            categoryTitle = selectedCategory!!.title,
            browseId = selectedCategory!!.browseId,
            params = selectedCategory!!.params,
            activeAccount = activeAccount,
            onBack = { selectedCategory = null },
            onSongSelected = onSongSelected,
            onPlayQueue = onPlayQueue,
            modifier = modifier
        )
        return
    }

    val genres = listOf(
        GenreCard("Late Night Jazz", Color(0xFF1E3C72), Color(0xFF2A5298)),
        GenreCard("Lo-Fi & Coffee", Color(0xFF654EA3), Color(0xFFEAAFC8)),
        GenreCard("Audiophile Vinyl", Color(0xFF5A3F11), Color(0xFF9E782F)),
        GenreCard("Synthwave & Neon", Color(0xFF8A2387), Color(0xFFE94057)),
        GenreCard("Classical Acoustic", Color(0xFF134E5E), Color(0xFF71B280)),
        GenreCard("Ambient & Chill", Color(0xFF2C3E50), Color(0xFF3498DB))
    )

    // Live search debounced
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            onlineResults = emptyList()
            isSearching = false
        } else {
            isSearching = true
            delay(400) // debounce typing
            val results = onlineRepo.searchOnline(searchQuery.trim(), activeAccount?.cookie)
            onlineResults = results
            isSearching = false
        }
    }

    val localFiltered = remember(searchQuery, songs) {
        if (searchQuery.isBlank()) emptyList()
        else songs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artistName.contains(searchQuery, ignoreCase = true)
        }
    }

    val combinedResults = remember(localFiltered, onlineResults) {
        val seenIds = mutableSetOf<String>()
        val combined = mutableListOf<SongEntity>()
        for (s in localFiltered) {
            seenIds.add(s.songId)
            combined.add(s)
        }
        for (s in onlineResults) {
            if (s.songId !in seenIds) {
                seenIds.add(s.songId)
                combined.add(s)
            }
        }
        combined
    }

    var selectedFilter by remember { mutableStateOf(ExploreSearchFilter.ALL) }

    val filteredDisplayResults = remember(combinedResults, selectedFilter, localFiltered, onlineResults) {
        when (selectedFilter) {
            ExploreSearchFilter.ALL -> combinedResults
            ExploreSearchFilter.SONGS -> combinedResults.filter { !it.title.isNullOrBlank() }
            ExploreSearchFilter.ALBUMS -> combinedResults.distinctBy { it.albumTitle ?: it.title }
            ExploreSearchFilter.ARTISTS -> combinedResults.distinctBy { it.artistName }
            ExploreSearchFilter.YOUTUBE_STREAM -> onlineResults
            ExploreSearchFilter.LIBRARY -> localFiltered
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Search Input Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search songs, artists, vinyl releases...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
        )

        // ArchiveTune Search Filter Pills Row
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ExploreSearchFilter.values()) { filter ->
                val isSelected = selectedFilter == filter
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedFilter = filter
                    },
                    label = {
                        Text(
                            text = filter.label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Done,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    shape = RoundedCornerShape(16.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = null
                )
            }
        }

        if (isSearching) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // If searching, show combined results
            if (searchQuery.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedFilter.label.uppercase()} (${filteredDisplayResults.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isSearching) {
                            Text("Searching online...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (filteredDisplayResults.isEmpty() && !isSearching) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text("No tracks found for \"$searchQuery\"", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Try another artist, album title, or track name.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                items(filteredDisplayResults) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (onPlayQueue != null) {
                                    val idx = songs.indexOfFirst { it.songId == song.songId }.coerceAtLeast(0)
                                    onPlayQueue(songs, idx)
                                } else {
                                    onSongSelected(song)
                                }
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Artwork
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(appearance.artworkShape.radius))
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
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
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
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
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = song.artistName,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = if (song.inLibrary) "LIBRARY" else "STREAM",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (onPlayQueue != null && onlineResults.isNotEmpty()) {
                                    val idx = onlineResults.indexOfFirst { it.songId == song.songId }.coerceAtLeast(0)
                                    onPlayQueue(onlineResults, idx)
                                } else {
                                    onSongSelected(song)
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.PlayCircleFilled, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            } else {
                // Explore Moods & Genres Grid
                item {
                    Text(
                        text = "MOOD & GENRES",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    if (isLoadingCategories && moodAndGenres.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            moodAndGenres.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        val baseColor = Color(item.stripeColor)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(84.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            baseColor,
                                                            baseColor.copy(alpha = 0.65f)
                                                        )
                                                    )
                                                )
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectedCategory = item
                                                }
                                                .padding(14.dp),
                                            contentAlignment = Alignment.BottomStart
                                        ) {
                                            Text(
                                                text = item.title,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Global Top Charts
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "TOP 100 MUSIC CHARTS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val charts = listOf(
                            Triple("Global Top 100", "Official Worldwide Chart", Color(0xFFD4AF37)),
                            Triple("US Hot 100", "Billboard & Streaming", Color(0xFF1E88E5)),
                            Triple("UK Official Singles", "BBC Radio & Streams", Color(0xFFE53935)),
                            Triple("Japan Hot 100", "Oricon & Streaming", Color(0xFF8E24AA)),
                            Triple("India Top 50", "Trending Bollywood & Indie", Color(0xFFFB8C00))
                        )

                        items(charts) { (title, subtitle, accent) ->
                            Card(
                                modifier = Modifier
                                    .width(160.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        searchQuery = title.split(" ").first()
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(accent.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Public, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("▲ Live Stream Available", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Trending Studio Library Tracks
                if (songs.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "TRENDING ON VINYLTUNE",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    items(songs.take(10)) { song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (onPlayQueue != null) {
                                    val idx = songs.indexOfFirst { it.songId == song.songId }.coerceAtLeast(0)
                                    onPlayQueue(songs, idx)
                                } else {
                                    onSongSelected(song)
                                }
                            }
                            .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(appearance.artworkShape.radius))
                                    .background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artistName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.PlayCircleFilled, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }
}
