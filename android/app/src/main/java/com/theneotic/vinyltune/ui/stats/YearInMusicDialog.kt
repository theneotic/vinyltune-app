package com.theneotic.vinyltune.ui.stats

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.core.database.dao.ArtistStatResult
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.ui.theme.*

@Composable
fun YearInMusicDialog(
    totalPlayTimeMs: Long,
    totalPlays: Int,
    topArtists: List<ArtistStatResult>,
    topSongs: List<SongEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentSlide by remember { mutableIntStateOf(0) }
    val totalHours = totalPlayTimeMs / (1000 * 60 * 60)
    val topSong = topSongs.firstOrNull()
    val topArtist = topArtists.firstOrNull()

    val slideGradients = listOf(
        listOf(Color(0xFF2A1604), Color(0xFF100A03), PureBlack),
        listOf(Color(0xFF071F28), Color(0xFF040E14), PureBlack),
        listOf(Color(0xFF210826), Color(0xFF0F0413), PureBlack)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(slideGradients[currentSlide % slideGradients.size]))
                .padding(24.dp)
        ) {
            // Close & Share Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..2).forEach { index ->
                        Box(
                            modifier = Modifier
                                .height(4.dp)
                                .width(if (index == currentSlide) 28.dp else 12.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (index == currentSlide) VinylGold else BorderSubtle)
                        )
                    }
                }

                IconButton(onClick = {
                    val shareMsg = buildString {
                        append("✨ My Vinyltune Wrapped ✨\n\n")
                        append("⏳ ${totalHours} Hours of Vinyl Playback\n")
                        append("💿 $totalPlays Total Tracks Spun\n")
                        if (topSong != null) append("🎵 Top Anthem: \"${topSong.title}\" by ${topSong.artistName}\n")
                        if (topArtist != null) append("👑 Top Artist: ${topArtist.artistName}\n")
                        append("\n🎶 Spun on Vinyltune")
                    }
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, shareMsg)
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Vinyltune Wrapped"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = VinylGold)
                }
            }

            // Slide Contents
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 80.dp),
                contentAlignment = Alignment.Center
            ) {
                when (currentSlide) {
                    0 -> {
                        // Slide 1: Total Listening Time
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = VinylGold, modifier = Modifier.size(56.dp))
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "VINYLTUNE WRAPPED",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp,
                                color = VinylGold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "You spent",
                                fontSize = 20.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = "$totalHours HOURS",
                                fontSize = 48.sp,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary
                            )
                            Text(
                                text = "spinning music across $totalPlays tracks on your turntable.",
                                fontSize = 15.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                    1 -> {
                        // Slide 2: Top Artist
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(56.dp))
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "TOP ARTIST",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp,
                                color = NeonCyan
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = topArtist?.artistName ?: "Various Artists",
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${topArtist?.totalPlays ?: 0} plays • Top Podium",
                                fontSize = 14.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    2 -> {
                        // Slide 3: Anthem Song
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!topSong?.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = topSong!!.coverUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(160.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(2.dp, VinylGold, RoundedCornerShape(20.dp))
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                            } else {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = VinylGold, modifier = Modifier.size(64.dp))
                                Spacer(modifier = Modifier.height(20.dp))
                            }

                            Text(
                                text = "YOUR #1 ANTHEM",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp,
                                color = VinylGold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = topSong?.title ?: "Master Track",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = topSong?.artistName ?: "Unknown Artist",
                                fontSize = 16.sp,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Spun ${topSong?.playCount ?: 0} times",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VinylGold
                            )
                        }
                    }
                }
            }

            // Bottom Navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentSlide > 0) {
                    TextButton(onClick = { currentSlide-- }) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = TextSecondary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Prev", color = TextSecondary)
                    }
                } else {
                    Spacer(modifier = Modifier.width(60.dp))
                }

                if (currentSlide < 2) {
                    Button(
                        onClick = { currentSlide++ },
                        colors = ButtonDefaults.buttonColors(containerColor = VinylGold)
                    ) {
                        Text("Next", color = PureBlack, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = PureBlack)
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = VinylGold)
                    ) {
                        Text("Done", color = PureBlack, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
