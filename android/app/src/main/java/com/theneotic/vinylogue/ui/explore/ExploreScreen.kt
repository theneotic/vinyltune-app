package com.theneotic.vinylogue.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.ui.theme.*

data class GenreCard(val name: String, val startColor: Color, val endColor: Color)

@Composable
fun ExploreScreen(
    songs: List<SongEntity>,
    onSongSelected: (SongEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    val genres = listOf(
        GenreCard("Late Night Jazz", Color(0xFF1E3C72), Color(0xFF2A5298)),
        GenreCard("Lo-Fi & Coffee", Color(0xFF654EA3), Color(0xFFEAAFC8)),
        GenreCard("Audiophile Vinyl", Color(0xFF5A3F11), Color(0xFF9E782F)),
        GenreCard("Synthwave & Neon", Color(0xFF8A2387), Color(0xFFE94057)),
        GenreCard("Classical Acoustic", Color(0xFF134E5E), Color(0xFF71B280)),
        GenreCard("Ambient & Chill", Color(0xFF2C3E50), Color(0xFF3498DB))
    )

    val filteredSongs = if (searchQuery.isBlank()) {
        songs
    } else {
        songs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artistName.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Search Input Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search songs, artists, vinyl releases...", color = TextSecondary) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = VinylGold) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextSecondary)
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = DarkSurfaceCard,
                unfocusedContainerColor = DarkSurfaceCard,
                focusedBorderColor = VinylGold,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        )

        LazyColumn(
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // If searching, show filtered songs
            if (searchQuery.isNotBlank()) {
                item {
                    Text(
                        text = "SEARCH RESULTS (${filteredSongs.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = VinylGold
                    )
                }

                items(filteredSongs) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkSurfaceCard)
                            .clickable { onSongSelected(song) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VinylGold, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(song.artistName, fontSize = 12.sp, color = TextSecondary)
                        }
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextSecondary)
                    }
                }
            } else {
                // Explore Moods & Genres Grid
                item {
                    Text(
                        text = "EXPLORE MOODS & GENRES",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = VinylGold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        genres.chunked(2).forEach { rowGenres ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowGenres.forEach { genre ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(84.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(genre.startColor, genre.endColor)
                                                )
                                            )
                                            .clickable {
                                                searchQuery = genre.name.split(" ").first()
                                            }
                                            .padding(14.dp),
                                        contentAlignment = Alignment.BottomStart
                                    ) {
                                        Text(
                                            text = genre.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Global & Country Top 100 Charts (Feature 45)
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "TOP 100 MUSIC CHARTS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = VinylGold,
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
                                        searchQuery = title.split(" ").first()
                                    },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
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
                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(subtitle, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("▲ Updated Today", fontSize = 10.sp, color = VinylGold, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Trending Tracks
                item {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "TRENDING ON VINYLOGUE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = VinylGold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                items(songs.take(10)) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkSurfaceCard)
                            .clickable { onSongSelected(song) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkSurfaceHighlight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = VinylGold, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(song.artistName, fontSize = 12.sp, color = TextSecondary)
                        }
                        Icon(Icons.Rounded.PlayCircleFilled, contentDescription = null, tint = VinylGold, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}
