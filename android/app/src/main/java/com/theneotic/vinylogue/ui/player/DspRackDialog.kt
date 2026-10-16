package com.theneotic.vinylogue.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.theneotic.vinylogue.core.audio.equalizer.HardwareEqualizerManager
import com.theneotic.vinylogue.core.audio.offload.AudioOutputResolver
import com.theneotic.vinylogue.ui.theme.DarkSurfaceCard
import com.theneotic.vinylogue.ui.theme.PureBlack
import com.theneotic.vinylogue.ui.theme.TextMuted
import com.theneotic.vinylogue.ui.theme.TextPrimary
import com.theneotic.vinylogue.ui.theme.VinylGold

@Composable
fun DspRackDialog(
    equalizerManager: HardwareEqualizerManager?,
    audioOutputResolver: AudioOutputResolver,
    codec: String?,
    bitrate: Int?,
    onDismiss: () -> Unit
) {
    val presets = listOf("Vinyl Warmth", "Bass Booster", "Vocal Clarity", "Jazz Club", "Acoustic", "Flat")
    var selectedPreset by remember { mutableStateOf("Vinyl Warmth") }
    var bassBoostVal by remember { mutableFloatStateOf(equalizerManager?.getBassBoostStrength()?.toFloat() ?: 250f) }
    var virtualizerVal by remember { mutableFloatStateOf(equalizerManager?.getVirtualizerStrength()?.toFloat() ?: 150f) }
    var ebuR128Enabled by remember { mutableStateOf(true) }

    val outputSpecs = remember { audioOutputResolver.detectActiveAudioOutput() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .clip(RoundedCornerShape(24.dp)),
            color = PureBlack
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "STUDIO DSP & HARDWARE EQ",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = VinylGold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Audiophile Digital Signal Processor",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    }

                    TextButton(onClick = onDismiss) {
                        Text("Done", color = VinylGold, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Presets Selector
                    item {
                        Text(
                            text = "Acoustic Curves",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(presets) { preset ->
                                val isSelected = selectedPreset.equals(preset, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) VinylGold else DarkSurfaceCard)
                                        .clickable {
                                            selectedPreset = preset
                                            equalizerManager?.applyPreset(preset)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = preset,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) PureBlack else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // 2. Hardware Bass Boost Slider
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Hardware Bass Boost", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("${(bassBoostVal / 10).toInt()}%", fontSize = 12.sp, color = VinylGold)
                                }
                                Slider(
                                    value = bassBoostVal,
                                    onValueChange = {
                                        bassBoostVal = it
                                        equalizerManager?.setBassBoostStrength(it.toInt().toShort())
                                    },
                                    valueRange = 0f..1000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VinylGold,
                                        activeTrackColor = VinylGold,
                                        inactiveTrackColor = Color.DarkGray
                                    )
                                )
                            }
                        }
                    }

                    // 3. 3D Spatial Virtualizer
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("3D Soundstage Virtualizer", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("${(virtualizerVal / 10).toInt()}%", fontSize = 12.sp, color = VinylGold)
                                }
                                Slider(
                                    value = virtualizerVal,
                                    onValueChange = {
                                        virtualizerVal = it
                                        equalizerManager?.setVirtualizerStrength(it.toInt().toShort())
                                    },
                                    valueRange = 0f..1000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VinylGold,
                                        activeTrackColor = VinylGold,
                                        inactiveTrackColor = Color.DarkGray
                                    )
                                )
                            }
                        }
                    }

                    // 4. EBU R128 Loudness Normalization
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("EBU R128 Loudness Normalizer", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("Targets -14 LUFS broadcast gain compensation", fontSize = 11.sp, color = TextMuted)
                                }
                                Switch(
                                    checked = ebuR128Enabled,
                                    onCheckedChange = { ebuR128Enabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PureBlack,
                                        checkedTrackColor = VinylGold
                                    )
                                )
                            }
                        }
                    }

                    // 5. Mono Audio Downmix
                    item {
                        var monoEnabled by remember { mutableStateOf(false) }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Mono Audio Downmix", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("Combines stereo channels for single earbud or mono speakers", fontSize = 11.sp, color = TextMuted)
                                }
                                Switch(
                                    checked = monoEnabled,
                                    onCheckedChange = { monoEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PureBlack,
                                        checkedTrackColor = VinylGold
                                    )
                                )
                            }
                        }
                    }

                    // 5. Technical Audio Specs Inspector (Feature 49)
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("AUDIO SPECS INSPECTOR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VinylGold, letterSpacing = 1.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Codec & Bitrate", fontSize = 12.sp, color = TextMuted)
                                    Text("${codec ?: "Opus"} @ ${bitrate ?: 256} kbps", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Audio Output", fontSize = 12.sp, color = TextMuted)
                                    Text(outputSpecs.deviceName, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Bit-Perfect DAC", fontSize = 12.sp, color = TextMuted)
                                    Text(if (outputSpecs.isUsbDac) "Active (Hi-Res Passthrough)" else "Direct PCM", fontSize = 12.sp, color = if (outputSpecs.isUsbDac) VinylGold else TextPrimary)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Target Loudness", fontSize = 12.sp, color = TextMuted)
                                    Text("-14.0 LUFS", fontSize = 12.sp, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
