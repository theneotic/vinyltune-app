package com.theneotic.vinylogue.ui.player

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.theneotic.vinylogue.data.remote.lyrics.LyricsLine
import com.theneotic.vinylogue.ui.theme.*

@Composable
fun LyricsSheet(
    lyrics: List<LyricsLine>,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    songTitle: String = "Vinylogue Audio",
    artistName: String = "Unknown Artist"
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showTranslation by remember { mutableStateOf(false) }
    var showRomanization by remember { mutableStateOf(false) }
    var showTypographyControls by remember { mutableStateOf(false) }
    var showQuoteCardDialog by remember { mutableStateOf(false) }
    var customFontSizeSp by remember { mutableFloatStateOf(22f) }
    var lineSpacingMultiplier by remember { mutableFloatStateOf(1.2f) }

    val activeIndex = remember(currentPositionMs, lyrics) {
        val idx = lyrics.indexOfLast { it.startTimeMs <= currentPositionMs }
        if (idx >= 0) idx else 0
    }

    LaunchedEffect(activeIndex) {
        if (lyrics.isNotEmpty() && activeIndex in lyrics.indices) {
            listState.animateScrollToItem(
                index = (activeIndex - 2).coerceAtLeast(0)
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xE60A0A0E))
            .padding(horizontal = 24.dp)
    ) {
        // Header Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SYNCHRONIZED LYRICS",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = VinylGold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Typography Settings Toggle
                IconButton(onClick = { showTypographyControls = !showTypographyControls }) {
                    Icon(
                        imageVector = Icons.Rounded.FormatSize,
                        contentDescription = "Typography Settings",
                        tint = if (showTypographyControls) VinylGold else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Romanization / Phonetics Toggle
                IconButton(onClick = { showRomanization = !showRomanization }) {
                    Icon(
                        imageVector = Icons.Rounded.Spellcheck,
                        contentDescription = "Romanization",
                        tint = if (showRomanization) VinylGold else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Translation Toggle
                IconButton(onClick = { showTranslation = !showTranslation }) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = "Translate",
                        tint = if (showTranslation) VinylGold else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Share Quote Card
                if (lyrics.isNotEmpty()) {
                    IconButton(onClick = { showQuoteCardDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.FormatQuote,
                            contentDescription = "Quote Card",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Expandable Typography Slider Bar (Font Size & Line Spacing)
        AnimatedVisibility(visible = showTypographyControls) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    // Font Size Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Font Size", fontSize = 12.sp, color = TextSecondary)
                        Text("${customFontSizeSp.toInt()} sp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VinylGold)
                    }
                    Slider(
                        value = customFontSizeSp,
                        onValueChange = { customFontSizeSp = it },
                        valueRange = 16f..32f,
                        colors = SliderDefaults.colors(thumbColor = VinylGold, activeTrackColor = VinylGold)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Line Spacing Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Line Spacing", fontSize = 12.sp, color = TextSecondary)
                        Text(String.format("%.1fx", lineSpacingMultiplier), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VinylGold)
                    }
                    Slider(
                        value = lineSpacingMultiplier,
                        onValueChange = { lineSpacingMultiplier = it },
                        valueRange = 1.0f..1.8f,
                        colors = SliderDefaults.colors(thumbColor = VinylGold, activeTrackColor = VinylGold)
                    )
                }
            }
        }

        if (lyrics.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Acoustic instrumental or lyrics not available for this track.",
                    fontSize = 14.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy((16 * lineSpacingMultiplier).dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(lyrics) { index, line ->
                    val isActive = index == activeIndex
                    val isPast = index < activeIndex

                    val textColor = when {
                        isActive -> VinylGold
                        isPast -> TextSecondary.copy(alpha = 0.5f)
                        else -> TextPrimary.copy(alpha = 0.85f)
                    }

                    val activeFontSize = customFontSizeSp.sp
                    val inactiveFontSize = (customFontSizeSp * 0.78f).sp
                    val fontSize = if (isActive) activeFontSize else inactiveFontSize
                    val fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeekTo(line.startTimeMs) }
                            .padding(vertical = (4 * lineSpacingMultiplier).dp)
                    ) {
                        // Romanization phonetics above line
                        if (showRomanization && !line.romanization.isNullOrBlank()) {
                            Text(
                                text = line.romanization,
                                fontSize = (fontSize.value * 0.65f).sp,
                                color = VinylGold.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        Text(
                            text = line.text,
                            fontSize = fontSize,
                            fontWeight = fontWeight,
                            color = textColor,
                            lineHeight = (fontSize.value * lineSpacingMultiplier * 1.35f).sp
                        )

                        if (showTranslation && !line.translation.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = line.translation,
                                fontSize = (fontSize.value * 0.7f).sp,
                                color = TextSecondary,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                            )
                        }
                    }
                }
            }
        }
    }

    // Quote Card Share Dialog
    if (showQuoteCardDialog && lyrics.isNotEmpty()) {
        val activeLine = lyrics.getOrNull(activeIndex) ?: lyrics.first()
        Dialog(onDismissRequest = { showQuoteCardDialog = false }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "VINYLOGUE QUOTE CARD",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        color = VinylGold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureBlack),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "“",
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                                color = VinylGold,
                                lineHeight = 30.sp
                            )
                            Text(
                                text = activeLine.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (!activeLine.translation.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = activeLine.translation,
                                    fontSize = 13.sp,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "— $songTitle",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = VinylGold
                            )
                            Text(
                                text = artistName,
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showQuoteCardDialog = false },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                        ) {
                            Text("Close", fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val shareText = buildString {
                                    append("“").append(activeLine.text).append("”\n")
                                    if (!activeLine.translation.isNullOrBlank()) {
                                        append("(").append(activeLine.translation).append(")\n")
                                    }
                                    append("\n— ").append(songTitle).append(" • ").append(artistName)
                                    append("\n\n🎶 Listened on Vinylogue")
                                }
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Lyric Quote"))
                                showQuoteCardDialog = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = VinylGold)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = PureBlack, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", fontSize = 12.sp, color = PureBlack, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
