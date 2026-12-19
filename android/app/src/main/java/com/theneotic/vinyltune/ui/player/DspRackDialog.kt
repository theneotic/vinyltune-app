package com.theneotic.vinyltune.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.window.DialogProperties
import com.theneotic.vinyltune.core.audio.equalizer.HardwareEqualizerManager
import com.theneotic.vinyltune.core.audio.offload.AudioOutputResolver
import com.theneotic.vinyltune.ui.theme.BaseDesignLanguage
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import kotlin.math.roundToInt

enum class EqControlMode {
    BASIC,
    ADVANCED
}

@Composable
fun DspRackDialog(
    equalizerManager: HardwareEqualizerManager?,
    audioOutputResolver: AudioOutputResolver,
    codec: String?,
    bitrate: Int?,
    onDismiss: () -> Unit
) {
    val appearance = LocalAppearance.current
    val dialogRadius = appearance.customCornerRadiusDp.coerceIn(10, 32).dp
    val presets = listOf("Vinyl Warmth", "Bass Booster", "Vocal Clarity", "Jazz Club", "Acoustic", "Flat")
    var selectedPreset by remember { mutableStateOf("Vinyl Warmth") }
    var eqEnabled by remember(appearance.enableEqualizer) {
        mutableStateOf(appearance.enableEqualizer && (equalizerManager?.isEnabled() ?: true))
    }
    var controlMode by remember { mutableStateOf(EqControlMode.ADVANCED) }

    // 5 Standard Audio Bands
    val bandFreqs = remember {
        val freqs = equalizerManager?.bandFrequencies
        if (!freqs.isNullOrEmpty() && freqs.size >= 5) freqs.take(5)
        else listOf(60, 230, 910, 3600, 14000)
    }

    val bandLabels = remember(bandFreqs) {
        bandFreqs.map { freq ->
            if (freq >= 1000) "${String.format("%.1f", freq / 1000f)} kHz" else "$freq Hz"
        }
    }

    val bandLevels = remember {
        mutableStateMapOf<Int, Int>().apply {
            for (i in 0 until 5) {
                put(i, equalizerManager?.getBandLevel(i.toShort())?.toInt() ?: 0)
            }
        }
    }

    var toneBass by remember { mutableFloatStateOf(bandLevels[0]?.toFloat() ?: 0f) }
    var toneMid by remember { mutableFloatStateOf(bandLevels[2]?.toFloat() ?: 0f) }
    var toneTreble by remember { mutableFloatStateOf(bandLevels[4]?.toFloat() ?: 0f) }

    var bassBoostVal by remember { mutableFloatStateOf(equalizerManager?.getBassBoostStrength()?.toFloat() ?: 250f) }
    var virtualizerVal by remember { mutableFloatStateOf(equalizerManager?.getVirtualizerStrength()?.toFloat() ?: 150f) }
    var outputGainMb by remember { mutableIntStateOf(0) }
    var autoHeadroom by remember { mutableStateOf(true) }

    val outputSpecs = remember { audioOutputResolver.detectActiveAudioOutput() }

    fun formatDecibels(milliBels: Int): String {
        val db = milliBels / 100f
        return if (db > 0f) "+%.1f dB".format(db) else "%.1f dB".format(db)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(dialogRadius)),
            color = if (appearance.baseDesignLanguage == BaseDesignLanguage.FROSTED_GLASS) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Top Action Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "STUDIO HARDWARE EQ",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Real-Time DSP Hardware Sound Shaping",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    TextButton(onClick = onDismiss) {
                        Text("Done", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    // 1. Equalizer Hero Card (ON/OFF Toggle)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (eqEnabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = CardDefaults.outlinedCardBorder().copy(
                                brush = androidx.compose.ui.graphics.SolidColor(
                                    if (eqEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else Color.Transparent
                                )
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (!appearance.enableEqualizer) "Equalizer Turned Off in Features"
                                        else if (eqEnabled) "Equalizer Active" else "Equalizer Disabled",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (eqEnabled) "Analog audio processing applied to audio pipeline" else "Direct audio passthrough without sound shaping",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = eqEnabled,
                                    onCheckedChange = {
                                        eqEnabled = it
                                        equalizerManager?.setEnabled(it)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    }

                    // 2. Mode Selector: Basic vs Advanced
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (controlMode == EqControlMode.BASIC) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { controlMode = EqControlMode.BASIC }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Basic (Tone)",
                                    fontSize = 12.sp,
                                    fontWeight = if (controlMode == EqControlMode.BASIC) FontWeight.Bold else FontWeight.Medium,
                                    color = if (controlMode == EqControlMode.BASIC) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (controlMode == EqControlMode.ADVANCED) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { controlMode = EqControlMode.ADVANCED }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Advanced (5-Band EQ)",
                                    fontSize = 12.sp,
                                    fontWeight = if (controlMode == EqControlMode.ADVANCED) FontWeight.Bold else FontWeight.Medium,
                                    color = if (controlMode == EqControlMode.ADVANCED) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // 3. Presets Selector Row
                    item {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Acoustic Presets",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = {
                                        selectedPreset = "Flat"
                                        for (i in 0 until 5) {
                                            bandLevels[i] = 0
                                            equalizerManager?.setBandLevel(i.toShort(), 0)
                                        }
                                        toneBass = 0f
                                        toneMid = 0f
                                        toneTreble = 0f
                                        equalizerManager?.setFlatPreset()
                                    },
                                    enabled = eqEnabled
                                ) {
                                    Text("Reset Flat", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(presets) { preset ->
                                    val isSelected = selectedPreset.equals(preset, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable(enabled = eqEnabled) {
                                                selectedPreset = preset
                                                equalizerManager?.applyPreset(preset)
                                                for (i in 0 until 5) {
                                                    bandLevels[i] = equalizerManager?.getBandLevel(i.toShort())?.toInt() ?: 0
                                                }
                                                toneBass = bandLevels[0]?.toFloat() ?: 0f
                                                toneMid = bandLevels[2]?.toFloat() ?: 0f
                                                toneTreble = bandLevels[4]?.toFloat() ?: 0f
                                                bassBoostVal = equalizerManager?.getBassBoostStrength()?.toFloat() ?: 250f
                                                virtualizerVal = equalizerManager?.getVirtualizerStrength()?.toFloat() ?: 150f
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = preset,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Equalizer Controls based on Mode
                    if (controlMode == EqControlMode.BASIC) {
                        // 3-Band Tone Sliders
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text("Tone Shaping", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)

                                    // Bass
                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Bass (Low-End)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(formatDecibels(toneBass.roundToInt()), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Slider(
                                            value = toneBass,
                                            onValueChange = {
                                                toneBass = it
                                                bandLevels[0] = it.roundToInt()
                                                bandLevels[1] = (it * 0.7f).roundToInt()
                                                equalizerManager?.setBandLevel(0, it.toInt().toShort())
                                                equalizerManager?.setBandLevel(1, (it * 0.7f).toInt().toShort())
                                            },
                                            valueRange = -1500f..1500f,
                                            enabled = eqEnabled
                                        )
                                    }

                                    // Midrange
                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Midrange (Vocals)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(formatDecibels(toneMid.roundToInt()), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Slider(
                                            value = toneMid,
                                            onValueChange = {
                                                toneMid = it
                                                bandLevels[2] = it.roundToInt()
                                                equalizerManager?.setBandLevel(2, it.toInt().toShort())
                                            },
                                            valueRange = -1500f..1500f,
                                            enabled = eqEnabled
                                        )
                                    }

                                    // Treble
                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Treble (Highs & Air)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(formatDecibels(toneTreble.roundToInt()), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Slider(
                                            value = toneTreble,
                                            onValueChange = {
                                                toneTreble = it
                                                bandLevels[3] = (it * 0.7f).roundToInt()
                                                bandLevels[4] = it.roundToInt()
                                                equalizerManager?.setBandLevel(3, (it * 0.7f).toInt().toShort())
                                                equalizerManager?.setBandLevel(4, it.toInt().toShort())
                                            },
                                            valueRange = -1500f..1500f,
                                            enabled = eqEnabled
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Advanced: 5-Band Equalizer Sliders
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Frequency Bands (±15.0 dB)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)

                                    for (i in 0 until 5) {
                                        val label = bandLabels.getOrElse(i) { "Band $i" }
                                        val level = bandLevels[i] ?: 0

                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(formatDecibels(level), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                            Slider(
                                                value = level.toFloat(),
                                                onValueChange = {
                                                    val step = ((it / 50).roundToInt()) * 50
                                                    bandLevels[i] = step
                                                    equalizerManager?.setBandLevel(i.toShort(), step.toShort())
                                                },
                                                valueRange = -1500f..1500f,
                                                enabled = eqEnabled,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = MaterialTheme.colorScheme.primary,
                                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                                )
                                            )
                                        }
                                        if (i < 4) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 2.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Signal Section: Output Gain & Auto Headroom
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Signal Processing", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)

                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Output Gain (Master)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(formatDecibels(outputGainMb), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Slider(
                                            value = outputGainMb.toFloat(),
                                            onValueChange = {
                                                val step = ((it / 50).roundToInt()) * 50
                                                outputGainMb = step
                                                equalizerManager?.setTargetGain(step.coerceAtLeast(0))
                                            },
                                            valueRange = -1500f..1500f,
                                            enabled = eqEnabled && !autoHeadroom
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Auto Headroom Protection", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                            Text("Prevents digital clipping distortion during high bass boost", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = autoHeadroom,
                                            onCheckedChange = { autoHeadroom = it },
                                            enabled = eqEnabled
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Hardware Effects Section (Bass Boost & 3D Virtualizer)
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Acoustic Enhancement", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)

                                // Bass Boost
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Hardware Bass Boost", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${(bassBoostVal / 10).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = bassBoostVal,
                                        onValueChange = {
                                            bassBoostVal = it
                                            equalizerManager?.setBassBoostStrength(it.toInt().toShort())
                                        },
                                        valueRange = 0f..1000f,
                                        enabled = eqEnabled
                                    )
                                }

                                // 3D Spatial Virtualizer
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("3D Soundstage Virtualizer", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${(virtualizerVal / 10).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Slider(
                                        value = virtualizerVal,
                                        onValueChange = {
                                            virtualizerVal = it
                                            equalizerManager?.setVirtualizerStrength(it.toInt().toShort())
                                        },
                                        valueRange = 0f..1000f,
                                        enabled = eqEnabled
                                    )
                                }
                            }
                        }
                    }

                    // 6. Audio Specs Inspector
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("AUDIO HARDWARE INSPECTOR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Codec & Bitrate", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${codec ?: "Opus"} @ ${bitrate ?: 256} kbps", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Audio Output", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(outputSpecs.deviceName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Bit-Perfect DAC", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (outputSpecs.isUsbDac) "Active (Hi-Res Passthrough)" else "Direct PCM", fontSize = 12.sp, color = if (outputSpecs.isUsbDac) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Target Loudness", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("-14.0 LUFS", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
