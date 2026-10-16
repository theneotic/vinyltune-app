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
import com.theneotic.vinylogue.data.local.backup.BackupEngine
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.theneotic.vinylogue.data.remote.updates.AppReleaseInfo
import com.theneotic.vinylogue.data.remote.updates.UpdateChecker
import com.theneotic.vinylogue.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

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
    var audioQuality by remember { mutableStateOf("Opus 160 kbps (High)") }
    var contentCountry by remember { mutableStateOf("United States (US)") }
    var sponsorBlockEnabled by remember {
        mutableStateOf(com.theneotic.vinylogue.service.VinyloguePlaybackService.instance?.isSponsorBlockEnabled ?: true)
    }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }

    val backupEngine = remember { BackupEngine(context) }
    var backupStatusText by remember { mutableStateOf<String?>(null) }
    var cacheQuotaLimit by remember { mutableStateOf("2 GB") }
    var offlineScrobbleEnabled by remember { mutableStateOf(true) }
    var showLogcatDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val tempBackup = File(context.cacheDir, "vinylogue_export_temp.zip")
                    backupEngine.createBackupZip(tempBackup)
                    context.contentResolver.openOutputStream(uri)?.use { outStream ->
                        tempBackup.inputStream().use { inStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                    tempBackup.delete()
                    backupStatusText = "Library backup exported successfully!"
                } catch (e: Exception) {
                    backupStatusText = "Export failed: ${e.message}"
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val tempRestore = File(context.cacheDir, "vinylogue_restore_temp.zip")
                    context.contentResolver.openInputStream(uri)?.use { inStream ->
                        tempRestore.outputStream().use { outStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                    val ok = backupEngine.restoreFromArchive(tempRestore)
                    tempRestore.delete()
                    backupStatusText = if (ok) "Database restored successfully! Restart app to apply." else "Failed to restore database."
                } catch (e: Exception) {
                    backupStatusText = "Restore failed: ${e.message}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val usage = storageManager.calculateUsage()
        val mb = usage.totalBytes / (1024 * 1024)
        cacheUsageText = "${mb} MB cached"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "SETTINGS & PREFERENCES",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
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
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Theme Mode Selector
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Theme Display",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.values().forEach { mode ->
                                val isSelected = currentAppearance.themeMode == mode
                                val label = when (mode) {
                                    ThemeMode.OLED_BLACK -> "OLED Black"
                                    ThemeMode.DARK -> "Dark Studio"
                                    ThemeMode.LIGHT -> "Light Canvas"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else DarkSurfaceHighlight)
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
                                        color = if (isSelected) PureBlack else MaterialTheme.colorScheme.onSurface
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Accent Color Palette",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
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
                                        onAppearanceChanged(
                                            currentAppearance.copy(
                                                accentPalette = palette,
                                                customColorHex = "#%06X".format(0xFFFFFF and palette.primaryColor.value.toInt())
                                            )
                                        )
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
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else TextSecondary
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Album Artwork Corner Shape",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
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
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else DarkSurfaceHighlight)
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
                                        color = if (isSelected) PureBlack else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Backdrop Blur & Mini-Player Appearance Controls
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Backdrop & Mini-Player Effects",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        // Blur Strength Slider
                        Text(
                            text = "Backdrop Blur Strength: ${currentAppearance.blurStrength.toInt()} dp",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                        Slider(
                            value = currentAppearance.blurStrength,
                            onValueChange = { onAppearanceChanged(currentAppearance.copy(blurStrength = it)) },
                            valueRange = 10f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Mini-Player Glow Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mini-Player Album Aura Glow", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                                Text("Radiates ambient artwork colors beneath the floating player", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = currentAppearance.miniPlayerGlowEnabled,
                                onCheckedChange = { onAppearanceChanged(currentAppearance.copy(miniPlayerGlowEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Mini-Player Swipe to Skip Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Swipe to Change Song", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                                Text("Swipe left/right on mini-player to skip next/previous", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = currentAppearance.swipeToSkipEnabled,
                                onCheckedChange = { onAppearanceChanged(currentAppearance.copy(swipeToSkipEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary)
                            )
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

            // 3. STREAMING QUALITY & SPONSORBLOCK
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "STREAMING QUALITY & SPONSORBLOCK",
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
                        // SponsorBlock Auto-Skip Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SponsorBlock Auto-Skip", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Skips video intros, outros, sponsor shoutouts & sketch skits", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = sponsorBlockEnabled,
                                onCheckedChange = {
                                    sponsorBlockEnabled = it
                                    com.theneotic.vinylogue.service.VinyloguePlaybackService.instance?.isSponsorBlockEnabled = it
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Audio Bitrate & Codec
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Audio Quality & Codec", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                    Text("Preferred streaming stream format", fontSize = 11.sp, color = TextSecondary)
                                }
                                Text(audioQuality, fontSize = 12.sp, color = VinylGold, fontWeight = FontWeight.Medium)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Opus 160k", "AAC 256k", "64k Saver").forEach { q ->
                                    val isSelected = audioQuality.startsWith(q.take(4))
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) VinylGold else DarkSurfaceHighlight)
                                            .clickable { audioQuality = q }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = q,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) PureBlack else TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Content Country / Region Switcher
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Content Country / Region", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Region for charts, new releases & trending", fontSize = 11.sp, color = TextSecondary)
                            }
                            var showCountryMenu by remember { mutableStateOf(false) }
                            Box {
                                TextButton(onClick = { showCountryMenu = true }) {
                                    Text(contentCountry, fontSize = 12.sp, color = VinylGold)
                                }
                                DropdownMenu(
                                    expanded = showCountryMenu,
                                    onDismissRequest = { showCountryMenu = false },
                                    modifier = Modifier.background(DarkSurfaceElevated)
                                ) {
                                    listOf("United States (US)", "United Kingdom (GB)", "Japan (JP)", "India (IN)", "South Korea (KR)", "Germany (DE)", "France (FR)", "Brazil (BR)").forEach { country ->
                                        DropdownMenuItem(
                                            text = { Text(country, fontSize = 12.sp, color = TextPrimary) },
                                            onClick = {
                                                contentCountry = country
                                                showCountryMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. CLOUD SYNC & ACCOUNTS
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

            item {
                val spotifyAuth = remember { com.theneotic.vinylogue.data.remote.auth.SpotifyAuthManager(context) }
                var isSpotifyLoggedIn by remember { mutableStateOf(spotifyAuth.isLoggedIn()) }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                    modifier = Modifier.clickable {
                        (context as? android.app.Activity)?.let { act ->
                            if (!isSpotifyLoggedIn) {
                                spotifyAuth.launchLoginDialog(act) { success, _ ->
                                    isSpotifyLoggedIn = success
                                }
                            } else {
                                spotifyAuth.logout()
                                isSpotifyLoggedIn = false
                            }
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Spotify Account & Playlists", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(
                                text = if (isSpotifyLoggedIn) "Connected • Tap to disconnect or re-sync" else "Connect to import playlists & liked songs",
                                fontSize = 12.sp,
                                color = if (isSpotifyLoggedIn) Color(0xFF1DB954) else TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (isSpotifyLoggedIn) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = if (isSpotifyLoggedIn) Color(0xFF1DB954) else VinylGold
                        )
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

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Cache Quota Rule
                        Column {
                            Text("Automatic Cache Quota Limit", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text("Auto-purges oldest playback audio cache when limit reached", fontSize = 11.sp, color = TextSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("500 MB", "1 GB", "2 GB", "5 GB", "Unlimited").forEach { limit ->
                                    val isSelected = cacheQuotaLimit == limit
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) VinylGold else DarkSurfaceHighlight)
                                            .clickable { cacheQuotaLimit = limit }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = limit,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) PureBlack else TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        // Database Archive Backup & Restore
                        Column {
                            Text("Library Database Vault", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text("Export all playlists, song tags, scrobble history & settings", fontSize = 11.sp, color = TextSecondary)

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        exportBackupLauncher.launch("vinylogue_backup_${System.currentTimeMillis() / 1000}.zip")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = VinylGold),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = PureBlack, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export Backup", fontSize = 11.sp, color = PureBlack, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VinylGold),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = VinylGold, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore Archive", fontSize = 11.sp, color = VinylGold, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!backupStatusText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(backupStatusText!!, fontSize = 11.sp, color = VinylGold)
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
                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Offline Scrobble Vault", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Queue scrobbles while offline and sync on reconnect", fontSize = 11.sp, color = TextSecondary)
                            }
                            Switch(
                                checked = offlineScrobbleEnabled,
                                onCheckedChange = { offlineScrobbleEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VinylGold, checkedTrackColor = DarkSurfaceHighlight)
                            )
                        }
                    }
                }
            }

            // 7. DEVELOPER & LOGCAT CONSOLE
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "DEVELOPER & LOGCAT CONSOLE",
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
                                Text("Live Audio & Stream Logcat", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("Inspect real-time playback logs, audio events & export crash dumps", fontSize = 11.sp, color = TextSecondary)
                            }

                            Button(
                                onClick = { showLogcatDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight)
                            ) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = VinylGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Logcat", fontSize = 11.sp, color = TextPrimary)
                            }
                        }
                    }
                }
            }

            // 8. UPDATES & SYSTEM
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
                                Text("Vinylogue Studio v11.0.0", fontWeight = FontWeight.Bold, color = VinylGold)
                                Text(updateStatusText ?: "Up to date (Build 1100)", fontSize = 11.sp, color = TextSecondary)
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

    if (showLogcatDialog) {
        LogcatDialog(onDismiss = { showLogcatDialog = false })
    }
}
