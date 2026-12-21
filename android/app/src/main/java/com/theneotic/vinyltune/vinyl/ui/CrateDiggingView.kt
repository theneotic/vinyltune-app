package com.theneotic.vinyltune.vinyl.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.data.model.Song

/**
 * Vinyl-Mode **Crate Digging** library view with wooden record bins
 * and interactive 3D gatefold sleeve unboxing dialog.
 */
@Composable
fun CrateDiggingView(
    songs: List<Song>,
    onPlaySong: (Song) -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var inspectedSong by remember { mutableStateOf<Song?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF281A10), Color(0xFF1A110B), Color(0xFF120C08))
                )
            )
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "CRATE DIGGING",
                    color = Color(0xFFF0D4A8),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                )
                Text(
                    text = "${songs.size} records in your wooden bins",
                    color = Color(0xFFB39B77),
                    fontSize = 12.sp,
                )
            }
            VinylModeToggleSwitch(
                onOpenStudio = onOpenStudio,
                compact = true,
            )
        }

        Spacer(Modifier.height(14.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(bottom = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(
                items = songs,
                key = { idx, song -> "crate_${song.videoId}_$idx" },
            ) { idx, song ->
                val discTint = remember(song.videoId) {
                    val palette = listOf(
                        Color(0xFFD4A35A),
                        Color(0xFF2A9D8F),
                        Color(0xFFB53848),
                        Color(0xFF5D7BB8),
                        Color(0xFFE07A5F),
                    )
                    palette[(idx + song.videoId.hashCode().and(0xFF)) % palette.size]
                }
                CrateBinCard(
                    song = song,
                    discTint = discTint,
                    onClick = { inspectedSong = song },
                )
            }
        }
    }

    inspectedSong?.let { song ->
        GatefoldUnboxingDialog(
            song = song,
            onDismiss = { inspectedSong = null },
            onSpinRecord = {
                inspectedSong = null
                onPlaySong(song)
            },
        )
    }
}

@Composable
private fun CrateBinCard(
    song: Song,
    discTint: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF4A311E), Color(0xFF332012), Color(0xFF24160C))
                )
            )
            .border(1.dp, Color(0x44C89D66), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.08f),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Peeking colored vinyl disc behind sleeve
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f)
                    .align(Alignment.CenterEnd)
                    .offset(x = 2.dp),
            ) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(discTint, Color(0xFF14110F))),
                    radius = size.minDimension / 2f,
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.28f),
                    radius = size.minDimension * 0.36f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                )
                drawCircle(color = Color(0xFF1C1612), radius = size.minDimension * 0.16f)
            }

            // Album sleeve jacket
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF231810))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp)),
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = song.title,
            color = Color(0xFFF6EDE0),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = song.artist,
            color = Color(0xFFC4A77D),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GatefoldUnboxingDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSpinRecord: () -> Unit,
) {
    var opened by remember { mutableStateOf(false) }
    val flapAngle by animateFloatAsState(
        targetValue = if (opened) -18f else 0f,
        animationSpec = tween(550),
        label = "gatefoldFlap",
    )

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C140E))
                .border(1.dp, Color(0x55D4A35A), RoundedCornerShape(20.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "GATEFOLD SLEEVE",
                    color = Color(0xFFE6C28B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFFC8BEB2))
                }
            }

            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        rotationY = flapAngle
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2B2017))
                    .clickable { opened = !opened },
            )

            Spacer(Modifier.height(14.dp))
            Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color(0xFFD2B48C), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!song.albumName.isNullOrBlank()) {
                Text(song.albumName, color = Color(0xFF9C8973), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onSpinRecord,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD4A35A),
                    contentColor = Color(0xFF1A1208),
                ),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  SPIN ON TURNTABLE", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
        }
    }
}
