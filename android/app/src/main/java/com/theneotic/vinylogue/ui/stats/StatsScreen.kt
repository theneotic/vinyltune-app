package com.theneotic.vinylogue.ui.stats

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.theneotic.vinylogue.core.database.dao.ArtistStatResult
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.ui.theme.*

@Composable
fun StatsScreen(
    totalPlayTimeMs: Long,
    totalPlays: Int,
    topArtists: List<ArtistStatResult>,
    topSongs: List<SongEntity>,
    onSongSelected: (SongEntity) -> Unit,
    onOpenAccountSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalHours = totalPlayTimeMs / (1000 * 60 * 60)
    val totalMinutes = (totalPlayTimeMs / (1000 * 60)) % 60

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "LISTENING STATS",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        color = VinylGold
                    )
                    Text(
                        text = "Your Vinylogue Listening Journey",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                IconButton(
                    onClick = onOpenAccountSync,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = "Sync", tint = VinylGold)
                }
            }
        }

        // Metrics Banner (Total Hours & Tracks)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hours Played
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                    border = CardDefaults.outlinedCardBorder().copy(brush = Brush.linearGradient(listOf(VinylGold.copy(alpha = 0.5f), BorderSubtle)))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.AccessTime, contentDescription = null, tint = VinylGold, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (totalHours > 0) "${totalHours}h ${totalMinutes}m" else "${totalMinutes}m",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Time on Turntable",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Total Plays
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                    border = CardDefaults.outlinedCardBorder().copy(brush = Brush.linearGradient(listOf(NeonCyan.copy(alpha = 0.5f), BorderSubtle)))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "$totalPlays",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tracks Spun",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Top Artists Podium (1st, 2nd, 3rd)
        item {
            Text(
                text = "TOP ARTISTS PODIUM",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = VinylGold
            )

            if (topArtists.isEmpty()) {
                Text(
                    text = "Keep playing songs to reveal your top artists ranking.",
                    fontSize = 13.sp,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val first = topArtists.getOrNull(0)
                    val second = topArtists.getOrNull(1)
                    val third = topArtists.getOrNull(2)

                    // 2nd Place (Left)
                    second?.let {
                        PodiumColumn(
                            rank = 2,
                            name = it.artistName,
                            plays = it.totalPlays,
                            badgeColor = Color(0xFFC0C0C0), // Silver
                            height = 90.dp
                        )
                    }

                    // 1st Place (Center - Tallest)
                    first?.let {
                        PodiumColumn(
                            rank = 1,
                            name = it.artistName,
                            plays = it.totalPlays,
                            badgeColor = VinylGold, // Gold
                            height = 120.dp
                        )
                    }

                    // 3rd Place (Right)
                    third?.let {
                        PodiumColumn(
                            rank = 3,
                            name = it.artistName,
                            plays = it.totalPlays,
                            badgeColor = Color(0xFFCD7F32), // Bronze
                            height = 70.dp
                        )
                    }
                }
            }
        }

        // Top Songs Leaderboard
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "TOP SONGS LEADERBOARD",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = VinylGold
            )
        }

        if (topSongs.isEmpty()) {
            item {
                Text(
                    text = "Most played vinyl records will be ranked here.",
                    fontSize = 13.sp,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            itemsIndexed(topSongs.take(8)) { index, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkSurfaceCard)
                        .clickable { onSongSelected(song) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${index + 1}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (index == 0) VinylGold else TextSecondary,
                        modifier = Modifier.width(36.dp)
                    )

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkSurfaceHighlight),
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
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VinylGold)
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistName, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Text(
                        text = "${song.playCount} spins",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = VinylGold
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    rank: Int,
    name: String,
    plays: Int,
    badgeColor: Color,
    height: androidx.compose.ui.unit.Dp
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(96.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$rank",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = PureBlack
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = name,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$plays plays",
            fontSize = 10.sp,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(badgeColor.copy(alpha = 0.35f), DarkSurfaceCard)
                    )
                )
                .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
        )
    }
}
