package com.theneotic.vinylogue.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.theneotic.vinylogue.core.network.proxy.ProxyConfigManager
import com.theneotic.vinylogue.core.network.proxy.ProxyType
import com.theneotic.vinylogue.data.local.storage.StorageVaultManager
import com.theneotic.vinylogue.data.remote.updates.AppReleaseInfo
import com.theneotic.vinylogue.data.remote.updates.UpdateChecker
import com.theneotic.vinylogue.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    currentAppearance: VinylogueAppearance,
    onAppearanceChanged: (VinylogueAppearance) -> Unit,
    onOpenAccountSync: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageManager = remember { StorageVaultManager(context) }
    val updateChecker = remember { UpdateChecker() }

    var ebuR128Enabled by remember { mutableStateOf(true) }
    var crossfadeSeconds by remember { mutableFloatStateOf(4.0f) }
    var bitPerfectOffload by remember { mutableStateOf(false) }
    var incognitoMode by remember { mutableStateOf(false) }
    var dohEnabled by remember { mutableStateOf(true) }
    var aiFilterEnabled by remember { mutableStateOf(true) }
    var discordRpcEnabled by remember { mutableStateOf(true) }
    var cacheUsageText by remember { mutableStateOf("Calculating...") }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val usage = storageManager.calculateUsage()
        val mb = usage.totalBytes / (1024 * 1024)
        cacheUsageText = "${mb} MB cached"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureBlack)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "SETTINGS & PREFERENCES",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. APPEARANCE & THEME SECTION
            item {
                Text(
                    text = "APPEARANCE & THEMES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            // Theme Mode Selector
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Theme Display",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.values().forEach { mode ->
                                val isSelected = currentAppearance.themeMode == mode
                                val label = when (mode) {
                                    ThemeMode.OLED_BLACK -> "OLED Pure Black"
                                    ThemeMode.DARK -> "Dark Studio"
                                    ThemeMode.LIGHT -> "Light Canvas"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) VinylGold else DarkSurfaceHighlight)
                                        .clickable {
                                            onAppearanceChanged(currentAppearance.copy(themeMode = mode))
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) PureBlack else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Accent Palette Swatches
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Accent Color Palette",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(AccentPalette.values()) { palette ->
                                val isSelected = currentAppearance.accentPalette == palette
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable {
                                        onAppearanceChanged(currentAppearance.copy(accentPalette = palette))
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(palette.primaryColor)
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) Color.White else BorderSubtle,
                                                shape = CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = palette.displayName.split(" ").first(),
                                        fontSize = 10.sp,
                                        color = if (isSelected) VinylGold else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Artwork Shape Customizer
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Album Artwork Corner Shape",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ArtworkCornerShape.values().forEach { shape ->
                                val isSelected = currentAppearance.artworkShape == shape
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) VinylGold else DarkSurfaceHighlight)
                                        .clickable {
                                            onAppearanceChanged(currentAppearance.copy(artworkShape = shape))
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shape.displayName,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) PureBlack else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. PLAYBACK & AUDIO ENGINE
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "PLAYBACK & DSP ENGINE",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // EBU R128 Loudness
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("EBU R128 ReplayGain", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Automatic volume normalization across tracks", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = ebuR128Enabled,
                                onCheckedChange = { ebuR128Enabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }

                        Divider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Crossfade Duration
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dual-Sink Bezier Crossfade", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("${crossfadeSeconds.toInt()} seconds gapless overlap", fontSize = 11.sp, color = TextSecondary)
                            }
                            Slider(
                                value = crossfadeSeconds,
                                onValueChange = { crossfadeSeconds = it },
                                valueRange = 0f..12f,
                                modifier = Modifier.width(110.dp),
                                colors = SliderDefaults.colors(thumbColor = VinylGold, activeTrackColor = VinylGold)
                            )
                        }

                        Divider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Bit-Perfect Audio Offload
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bit-Perfect Audio Offload", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Direct hardware DAC decoding for audiophile playback", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = bitPerfectOffload,
                                onCheckedChange = { bitPerfectOffload = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }
                    }
                }
            }

            // 3. CLOUD SYNC & ACCOUNTS
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ACCOUNTS & CLOUD SYNC",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                    modifier = Modifier.clickable { onOpenAccountSync() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("YouTube Music & Google Account", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text("Manage library syncing and account credentials", fontSize = 12.sp, color = TextSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = VinylGold)
                    }
                }
            }

            // 4. NETWORK & PRIVACY
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "NETWORK & PRIVACY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("DNS-over-HTTPS (DoH)", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Cloudflare 1.1.1.1 encrypted DNS resolution", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = dohEnabled,
                                onCheckedChange = { dohEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }

                        Divider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Incognito Turntable Mode", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Pause history tracking and offline scrobbles", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = incognitoMode,
                                onCheckedChange = { incognitoMode = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }
                    }
                }
            }

            // 5. STORAGE VAULT & CACHE
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "STORAGE VAULT & PURGE",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Storage Footprint", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text(cacheUsageText, fontSize = 12.sp, color = VinylGold)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            storageManager.clearAudioCache()
                                            val usage = storageManager.calculateUsage()
                                            cacheUsageText = "${usage.totalBytes / (1024 * 1024)} MB cached"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Clear Audio", fontSize = 11.sp, color = TextPrimary)
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            storageManager.clearImageThumbnails()
                                            val usage = storageManager.calculateUsage()
                                            cacheUsageText = "${usage.totalBytes / (1024 * 1024)} MB cached"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Clear Images", fontSize = 11.sp, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            // 6. AI FILTER & DISCORD RPC
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "CONTENT INTELLIGENCE & SOCIAL",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Filter AI Music Spam", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Automatically block synthetic AI clone tracks", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = aiFilterEnabled,
                                onCheckedChange = { aiFilterEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }

                        Divider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Discord Rich Presence", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Broadcast currently spinning vinyl on Discord", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = discordRpcEnabled,
                                onCheckedChange = { discordRpcEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }
                    }
                }
            }

            // 7. UPDATES & SYSTEM
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "SOFTWARE UPDATES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = VinylGold
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Vinylogue Studio v10.0.0", fontWeight = FontWeight.Bold, color = VinylGold)
                                Text(updateStatusText ?: "Up to date (Build 1000)", fontSize = 11.sp, color = TextSecondary)
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        isCheckingUpdate = true
                                        val info = updateChecker.checkForUpdates()
                                        updateInfo = info
                                        isCheckingUpdate = false
                                        updateStatusText = if (info != null && info.isNewerThanCurrent) {
                                            "New version available: ${info.tagName}"
                                        } else {
                                            "You're running the latest version"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = VinylGold),
                                enabled = !isCheckingUpdate
                            ) {
                                Text(if (isCheckingUpdate) "Checking..." else "Check Updates", color = PureBlack, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
