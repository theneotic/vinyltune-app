/*
 * Copyright (C) 2026 Vinyltune Project
 * Stats for Nerds Audiophile Telemetry Modal
 */
package com.theneotic.vinyltune.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.domain.model.NerdStats

@Composable
fun NerdStatsModal(
    stats: NerdStats.Snapshot,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    loudnessLufs: Float? = null,
    peakHeadroomDb: Float? = null,
) {
    val isLossless = stats.isLossless
    val isDowngraded = stats.downgraded

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)),
        color = Color(0xFF14171E).copy(alpha = 0.95f),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stats for Nerds",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isDowngraded) {
                        Text(
                            text = "DOWNGRADED",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFB74D),
                            modifier = Modifier
                                .background(Color(0xFFFFB74D).copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (isLossless) {
                        Text(
                            text = if (stats.isHiRes) "HI-RES LOSSLESS" else "LOSSLESS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF3DDC84),
                            modifier = Modifier
                                .background(Color(0xFF3DDC84).copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            NerdStatRow("Codec", NerdStats.codecLabel(stats.mimeType) ?: stats.mimeType ?: "PCM / AAC")
            NerdStatRow("Container", stats.container?.takeIf { it.isNotBlank() } ?: "M4A / DASH")
            NerdStatRow(
                "Sample Rate",
                stats.sampleRateHz?.let { "%.1f kHz".format(it / 1000.0) } ?: "—"
            )
            NerdStatRow("Bit Depth", stats.bitDepth?.let { "$it-bit" } ?: "—")
            NerdStatRow(
                "Channels",
                when (val ch = stats.channels) {
                    2 -> "Stereo (2.0)"
                    null -> "—"
                    else -> "$ch Channels"
                }
            )
            NerdStatRow(
                "PCM Throughput",
                stats.pcmDataRateKbps?.let { "$it kbps" } ?: stats.bitrateKbps?.let { "$it kbps" } ?: "—"
            )
            stats.claimed?.summary?.let { promised ->
                NerdStatRow("Promised Format", promised)
            }
            stats.sourceName?.let { src ->
                NerdStatRow("Source", src)
            }
            loudnessLufs?.let { lufs ->
                NerdStatRow("Loudness LUFS", "%.1f LUFS".format(lufs))
            }
            peakHeadroomDb?.let { peak ->
                NerdStatRow("Headroom Margin", "%.2f dBFS".format(peak))
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Close", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun NerdStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            color = Color.White
        )
    }
}
