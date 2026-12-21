package com.theneotic.vinyltune.vinyl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.vinyl.model.PlinthStyle
import com.theneotic.vinyltune.vinyl.model.StylusEffect
import com.theneotic.vinyltune.vinyl.model.VinylPressing
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager

/**
 * Landscape **Dual-Deck DJ Mode** matching the uploaded concept mockup:
 * - Deck A (current track, brass/gold accent)
 * - Central mixer column (crossfader + EQ balance label + BPM readout)
 * - Deck B (up-next track, electric cyan accent)
 */
@Composable
fun DualDeckDjScreen(
    deckATitle: String,
    deckAArtist: String,
    deckBTitle: String,
    deckBArtist: String,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onCrossfadeChanged: (Float) -> Unit,
    onNextTrack: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val deckConfig by VinylModeManager.deck.collectAsState()
    val experience by VinylModeManager.experience.collectAsState()
    var crossfader by remember { mutableFloatStateOf(0.18f) }

    val deckAPalette = remember {
        VinylPaletteColors(
            dominant = Color(0xFFD4A35A),
            secondary = Color(0xFFFFE082),
            glow = Color(0xFFFFB74D),
            labelBg = Color(0xFF281C0E),
        )
    }
    val deckBPalette = remember {
        VinylPaletteColors(
            dominant = Color(0xFF26A6D8),
            secondary = Color(0xFF81D4FA),
            glow = Color(0xFF29B6F6),
            labelBg = Color(0xFF0E1D28),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF1A1511), Color(0xFF0E0F12), Color(0xFF101820))
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Vinyltune",
                color = Color(0xFFE6DFD5),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "DUAL-DECK DJ MODE",
                color = Color(0xFF4FC3F7),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit DJ Mode", tint = Color(0xFFD8D2CA))
            }
        }

        // Main twin decks + mixer column
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Deck A
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CustomVinylTurntable(
                    config = deckConfig.copy(
                        plinthStyle = PlinthStyle.WALNUT_WOOD,
                        vinylPressing = VinylPressing.AUTO_SPLATTER,
                        stylusEffect = StylusEffect.FIRE_BURNOUT,
                    ),
                    palette = deckAPalette,
                    isPlaying = isPlaying && crossfader < 0.9f,
                    progress = progress,
                    title = deckATitle,
                    artist = deckAArtist,
                    graphicsTier = experience.graphicsTier,
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "DECK A • $deckATitle",
                    color = Color(0xFFFFD54F),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Center DJ Mixer Column
            Column(
                modifier = Modifier
                    .width(148.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xCC18191C))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "MIXER",
                    color = Color(0xFF9EA6B0),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (crossfader < 0.4f) "DECK A FOCUS" else if (crossfader > 0.6f) "DECK B FOCUS" else "BLEND",
                        color = Color(0xFFE6E9EE),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Slider(
                        value = crossfader,
                        onValueChange = {
                            crossfader = it
                            onCrossfadeChanged(it)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFE6C28B),
                            activeTrackColor = Color(0xFFD4A35A),
                            inactiveTrackColor = Color(0xFF29B6F6),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("A", color = Color(0xFFFFD54F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("B", color = Color(0xFF4FC3F7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onTogglePlay,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD4A35A),
                            contentColor = Color(0xFF1A1208),
                        ),
                        modifier = Modifier.weight(1f).height(36.dp),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Button(
                        onClick = onNextTrack,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF26A6D8),
                            contentColor = Color(0xFF0A141C),
                        ),
                        modifier = Modifier.weight(1f).height(36.dp),
                    ) {
                        Text("MIX", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Deck B (Up Next)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CustomVinylTurntable(
                    config = deckConfig.copy(
                        plinthStyle = PlinthStyle.BRUSHED_ALUMINUM_DJ,
                        vinylPressing = VinylPressing.LIQUID_FILLED,
                        stylusEffect = StylusEffect.LIGHTNING,
                    ),
                    palette = deckBPalette,
                    isPlaying = isPlaying && crossfader > 0.1f,
                    progress = 0.08f,
                    title = deckBTitle.ifBlank { "Up Next" },
                    artist = deckBArtist.ifBlank { "Queue Deck B" },
                    graphicsTier = experience.graphicsTier,
                    onTogglePlay = onNextTrack,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "DECK B • ${deckBTitle.ifBlank { "Up Next" }}",
                    color = Color(0xFF4FC3F7),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
