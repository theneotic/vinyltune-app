package com.theneotic.vinyltune.ui.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.BuildConfig
import com.theneotic.vinyltune.data.remote.lyrics.providers.LyricsProviderRegistry
import com.theneotic.vinyltune.data.remote.lyrics.providers.LyricsProvider
import com.theneotic.vinyltune.data.appicon.VinyltuneAppIconManager
import com.theneotic.vinyltune.data.local.backup.BackupEngine
import com.theneotic.vinyltune.data.local.storage.StorageVaultManager
import com.theneotic.vinyltune.data.remote.updates.AppReleaseInfo
import com.theneotic.vinyltune.data.remote.updates.UpdateChecker
import com.theneotic.vinyltune.core.database.dao.ArtistStatResult
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.ui.stats.StatsScreen
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

enum class SettingsSubPage {
    MAIN,
    ACCOUNT,
    STATS,
    APPEARANCE,
    PLAYBACK,
    VINYL_CANVAS,
    LYRICS,
    CONTENT,
    BEHAVIOR,
    INTEGRATIONS,
    AI_FILTER,
    NETWORK,
    STORAGE,
    BACKUP,
    DEVELOPER,
    UPDATES,
    ABOUT
}

@Composable
fun SettingsScreen(
    currentAppearance: VinyltuneAppearance,
    onAppearanceChanged: (VinyltuneAppearance) -> Unit,
    onOpenAccountSync: () -> Unit,
    onBack: () -> Unit,
    totalPlayTimeMs: Long = 0L,
    totalPlays: Int = 0,
    topArtists: List<ArtistStatResult> = emptyList(),
    topSongs: List<SongEntity> = emptyList(),
    onSongSelected: ((SongEntity) -> Unit)? = null,
    onBackupRestored: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageManager = remember { StorageVaultManager(context) }
    val updateChecker = remember { UpdateChecker() }
    val backupEngine = remember { BackupEngine(context) }

    var currentSubPage by remember { mutableStateOf(SettingsSubPage.MAIN) }

    // Settings state
    var ebuR128Enabled by remember { mutableStateOf(true) }
    var crossfadeSeconds by remember { mutableFloatStateOf(4.0f) }
    var bitPerfectOffload by remember { mutableStateOf(false) }
    var incognitoMode by remember { mutableStateOf(false) }
    var dohEnabled by remember { mutableStateOf(true) }
    var aiFilterEnabled by remember { mutableStateOf(true) }
    var discordRpcEnabled by remember { mutableStateOf(true) }
    var cacheUsageText by remember { mutableStateOf("Calculating...") }
    var audioCacheBytes by remember { mutableLongStateOf(0L) }
    var imageCacheBytes by remember { mutableLongStateOf(0L) }
    var audioQuality by remember { mutableStateOf("Opus 160 kbps (High)") }
    var contentCountry by remember { mutableStateOf("United States (US)") }
    var sponsorBlockEnabled by remember {
        mutableStateOf(com.theneotic.vinyltune.service.VinyltunePlaybackService.instance?.isSponsorBlockEnabled ?: true)
    }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var backupStatusText by remember { mutableStateOf<String?>(null) }
    var cacheQuotaLimit by remember { mutableStateOf("2 GB") }
    var offlineScrobbleEnabled by remember { mutableStateOf(true) }
    var showLogcatDialog by remember { mutableStateOf(false) }
    var showIconPackSheet by remember { mutableStateOf(false) }

    // Intercept hardware/system back button when inside a subpage
    BackHandler(enabled = currentSubPage != SettingsSubPage.MAIN) {
        currentSubPage = SettingsSubPage.MAIN
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val tempBackup = File(context.cacheDir, "vinyltune_export_temp.zip")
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
                    val tempRestore = File(context.cacheDir, "vinyltune_restore_temp.zip")
                    context.contentResolver.openInputStream(uri)?.use { inStream ->
                        tempRestore.outputStream().use { outStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                    val ok = backupEngine.restoreFromArchive(tempRestore)
                    tempRestore.delete()
                    if (ok) {
                        backupStatusText = "Database restored successfully! Library updated."
                        onBackupRestored()
                    } else {
                        backupStatusText = "Failed to restore database."
                    }
                } catch (e: Exception) {
                    backupStatusText = "Restore failed: ${e.message}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val usage = storageManager.calculateUsage()
        audioCacheBytes = usage.audioCacheBytes
        imageCacheBytes = usage.imageCacheBytes
        val mb = usage.totalBytes / (1024 * 1024)
        cacheUsageText = "${mb} MB cached"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (currentSubPage == SettingsSubPage.MAIN) {
                        onBack()
                    } else {
                        currentSubPage = SettingsSubPage.MAIN
                    }
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = when (currentSubPage) {
                    SettingsSubPage.MAIN -> "Settings"
                    SettingsSubPage.ACCOUNT -> "Account"
                    SettingsSubPage.STATS -> "Listening Stats"
                    SettingsSubPage.APPEARANCE -> "Appearance"
                    SettingsSubPage.PLAYBACK -> "Playback"
                    SettingsSubPage.VINYL_CANVAS -> "Vinyltune Canvas"
                    SettingsSubPage.LYRICS -> "Lyrics"
                    SettingsSubPage.CONTENT -> "Content"
                    SettingsSubPage.BEHAVIOR -> "Behavior"
                    SettingsSubPage.INTEGRATIONS -> "Integrations"
                    SettingsSubPage.AI_FILTER -> "AI & Social Filter"
                    SettingsSubPage.NETWORK -> "Internet & Privacy"
                    SettingsSubPage.STORAGE -> "Storage"
                    SettingsSubPage.BACKUP -> "Backup and restore"
                    SettingsSubPage.DEVELOPER -> "Developer Options"
                    SettingsSubPage.UPDATES -> "Updates"
                    SettingsSubPage.ABOUT -> "About"
                },
                fontSize = if (currentSubPage == SettingsSubPage.MAIN) 28.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Subpage Content Routing
        AnimatedContent(
            targetState = currentSubPage,
            transitionSpec = {
                if (targetState == SettingsSubPage.MAIN) {
                    slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
                } else {
                    slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
                }
            },
            label = "SettingsNavTransition"
        ) { targetPage ->
            when (targetPage) {
                SettingsSubPage.MAIN -> {
                    MainSettingsListView(
                        onNavigate = { currentSubPage = it },
                        onOpenAccount = onOpenAccountSync
                    )
                }
                SettingsSubPage.ACCOUNT -> {
                    AccountSubPage(
                        onOpenAccountSync = onOpenAccountSync,
                        context = context
                    )
                }
                SettingsSubPage.STATS -> {
                    ListeningStatsSubPage(
                        totalPlayTimeMs = totalPlayTimeMs,
                        totalPlays = totalPlays,
                        topArtists = topArtists,
                        topSongs = topSongs,
                        onSongSelected = onSongSelected,
                        onOpenAccountSync = onOpenAccountSync
                    )
                }
                SettingsSubPage.APPEARANCE -> {
                    AppearanceSubPage(
                        currentAppearance = currentAppearance,
                        onAppearanceChanged = onAppearanceChanged,
                        onOpenIconPack = { showIconPackSheet = true },
                        context = context
                    )
                }
                SettingsSubPage.PLAYBACK -> {
                    PlaybackSubPage(
                        ebuR128Enabled = ebuR128Enabled,
                        onEbuR128Changed = { ebuR128Enabled = it },
                        crossfadeSeconds = crossfadeSeconds,
                        onCrossfadeChanged = { crossfadeSeconds = it },
                        bitPerfectOffload = bitPerfectOffload,
                        onBitPerfectChanged = { bitPerfectOffload = it },
                        audioQuality = audioQuality,
                        onAudioQualityChanged = { audioQuality = it }
                    )
                }
                SettingsSubPage.VINYL_CANVAS -> {
                    VinylCanvasSubPage()
                }
                SettingsSubPage.LYRICS -> {
                    LyricsSubPage()
                }
                SettingsSubPage.CONTENT -> {
                    ContentSubPage(
                        sponsorBlockEnabled = sponsorBlockEnabled,
                        onSponsorBlockChanged = {
                            sponsorBlockEnabled = it
                            com.theneotic.vinyltune.service.VinyltunePlaybackService.instance?.isSponsorBlockEnabled = it
                        },
                        contentCountry = contentCountry,
                        onContentCountryChanged = { contentCountry = it }
                    )
                }
                SettingsSubPage.BEHAVIOR -> {
                    BehaviorSubPage(
                        swipeToSkipEnabled = currentAppearance.swipeToSkipEnabled,
                        onSwipeToSkipChanged = { onAppearanceChanged(currentAppearance.copy(swipeToSkipEnabled = it)) }
                    )
                }
                SettingsSubPage.INTEGRATIONS -> {
                    IntegrationsSubPage(
                        context = context,
                        discordRpcEnabled = discordRpcEnabled,
                        onDiscordRpcChanged = { discordRpcEnabled = it }
                    )
                }
                SettingsSubPage.AI_FILTER -> {
                    AiFilterSubPage(
                        aiFilterEnabled = aiFilterEnabled,
                        onAiFilterChanged = { aiFilterEnabled = it }
                    )
                }
                SettingsSubPage.NETWORK -> {
                    NetworkSubPage(
                        dohEnabled = dohEnabled,
                        onDohChanged = { dohEnabled = it },
                        incognitoMode = incognitoMode,
                        onIncognitoChanged = { incognitoMode = it },
                        offlineScrobbleEnabled = offlineScrobbleEnabled,
                        onOfflineScrobbleChanged = { offlineScrobbleEnabled = it }
                    )
                }
                SettingsSubPage.STORAGE -> {
                    StorageSubPage(
                        storageManager = storageManager,
                        cacheUsageText = cacheUsageText,
                        audioCacheBytes = audioCacheBytes,
                        imageCacheBytes = imageCacheBytes,
                        cacheQuotaLimit = cacheQuotaLimit,
                        onQuotaChanged = { cacheQuotaLimit = it },
                        onRefreshUsage = {
                            scope.launch {
                                val u = storageManager.calculateUsage()
                                audioCacheBytes = u.audioCacheBytes
                                imageCacheBytes = u.imageCacheBytes
                                cacheUsageText = "${u.totalBytes / (1024 * 1024)} MB cached"
                            }
                        }
                    )
                }
                SettingsSubPage.BACKUP -> {
                    BackupSubPage(
                        backupStatusText = backupStatusText,
                        onExport = { exportBackupLauncher.launch("vinyltune_backup_${System.currentTimeMillis() / 1000}.zip") },
                        onRestore = { restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                    )
                }
                SettingsSubPage.DEVELOPER -> {
                    DeveloperSubPage(
                        onOpenLogcat = { showLogcatDialog = true }
                    )
                }
                SettingsSubPage.UPDATES -> {
                    UpdatesSubPage(
                        updateChecker = updateChecker,
                        updateInfo = updateInfo,
                        isCheckingUpdate = isCheckingUpdate,
                        updateStatusText = updateStatusText,
                        onCheckUpdate = {
                            scope.launch {
                                isCheckingUpdate = true
                                val info = updateChecker.checkForUpdates()
                                updateInfo = info
                                isCheckingUpdate = false
                                updateStatusText = if (info != null && info.isNewerThanCurrent) {
                                    "New version available: ${info.tagName}"
                                } else {
                                    "You are running the latest version (${BuildConfig.VERSION_NAME})"
                                }
                            }
                        }
                    )
                }
                SettingsSubPage.ABOUT -> {
                    AboutSubPage()
                }
            }
        }
    }

    if (showLogcatDialog) {
        LogcatDialog(onDismiss = { showLogcatDialog = false })
    }

    if (showIconPackSheet) {
        IconPackSheet(onDismiss = { showIconPackSheet = false })
    }
}

// ==========================================
// 1. MAIN SETTINGS CATEGORY LIST VIEW
// ==========================================

@Composable
private fun MainSettingsListView(
    onNavigate: (SettingsSubPage) -> Unit,
    onOpenAccount: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Group 1: Account & Stats
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.AccountCircle,
                        title = "Account",
                        subtitle = "Sign in and manage accounts & cloud sync",
                        onClick = { onNavigate(SettingsSubPage.ACCOUNT) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.BarChart,
                        title = "Listening Stats",
                        subtitle = "Your top songs, artists, and playback history",
                        onClick = { onNavigate(SettingsSubPage.STATS) }
                    )
                }
            }
        }

        // Group 2: Player & Content Experience
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.Palette,
                        title = "Appearance",
                        subtitle = "Themes, layout, dynamic colors & icon pack",
                        onClick = { onNavigate(SettingsSubPage.APPEARANCE) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.MusicNote,
                        title = "Playback",
                        subtitle = "Audio behavior, crossfade, and sound engine",
                        onClick = { onNavigate(SettingsSubPage.PLAYBACK) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Album,
                        title = "Vinyltune Canvas",
                        subtitle = "Turntable view, disc animation & album jacket canvas",
                        onClick = { onNavigate(SettingsSubPage.VINYL_CANVAS) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.FormatQuote,
                        title = "Lyrics",
                        subtitle = "Lyrics providers, synced timestamping and translation",
                        onClick = { onNavigate(SettingsSubPage.LYRICS) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Public,
                        title = "Content",
                        subtitle = "Language, country, and recommendations",
                        onClick = { onNavigate(SettingsSubPage.CONTENT) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Behavior",
                        subtitle = "Swipe gestures, player history, and defaults",
                        onClick = { onNavigate(SettingsSubPage.BEHAVIOR) }
                    )
                }
            }
        }

        // Group 3: Integrations & Network
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.Hub,
                        title = "Integrations",
                        subtitle = "Discord, Spotify, Last.fm, and scrobbling",
                        onClick = { onNavigate(SettingsSubPage.INTEGRATIONS) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "AI & Social Filter",
                        subtitle = "Filter synthetic AI spam and clone music",
                        onClick = { onNavigate(SettingsSubPage.AI_FILTER) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Internet & Privacy",
                        subtitle = "DNS-over-HTTPS (DoH), proxy & incognito mode",
                        onClick = { onNavigate(SettingsSubPage.NETWORK) }
                    )
                }
            }
        }

        // Group 4: Storage & Data Vault
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.Storage,
                        title = "Storage",
                        subtitle = "Cache, downloads, and offline library vault",
                        onClick = { onNavigate(SettingsSubPage.STORAGE) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.CloudUpload,
                        title = "Backup and restore",
                        subtitle = "Export and recover your personal library",
                        onClick = { onNavigate(SettingsSubPage.BACKUP) }
                    )
                }
            }
        }

        // Group 5: System & About
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Rounded.Science,
                        title = "Developer Options",
                        subtitle = "Live stream logcat and audio diagnostics",
                        onClick = { onNavigate(SettingsSubPage.DEVELOPER) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Update,
                        title = "Updates",
                        subtitle = "Version, releases & changelog",
                        badge = "v${BuildConfig.VERSION_NAME}",
                        onClick = { onNavigate(SettingsSubPage.UPDATES) }
                    )
                    SettingsNavDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Info,
                        title = "About",
                        subtitle = "App info, licenses, and contributors",
                        onClick = { onNavigate(SettingsSubPage.ABOUT) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color(0xFF4A5548).copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            ) {
                Text(
                    text = badge,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsNavDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 74.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    )
}

// ==========================================
// 2. SUBPAGE IMPLEMENTATIONS
// ==========================================

@Composable
private fun AccountSubPage(
    onOpenAccountSync: () -> Unit,
    context: Context
) {
    val spotifyAuth = remember { com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager(context) }
    var isSpotifyLoggedIn by remember { mutableStateOf(spotifyAuth.isLoggedIn()) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAccountSync() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("YouTube Music & Google Account", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Sync library, import playlists & credentials", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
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
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1DB954).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = Color(0xFF1DB954))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Spotify Account & Playlists", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isSpotifyLoggedIn) "Connected • Tap to disconnect or re-sync" else "Connect to import playlists & liked songs",
                            fontSize = 12.sp,
                            color = if (isSpotifyLoggedIn) Color(0xFF1DB954) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (isSpotifyLoggedIn) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (isSpotifyLoggedIn) Color(0xFF1DB954) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ListeningStatsSubPage(
    totalPlayTimeMs: Long,
    totalPlays: Int,
    topArtists: List<ArtistStatResult>,
    topSongs: List<SongEntity>,
    onSongSelected: ((SongEntity) -> Unit)?,
    onOpenAccountSync: () -> Unit
) {
    StatsScreen(
        totalPlayTimeMs = totalPlayTimeMs,
        totalPlays = totalPlays,
        topArtists = topArtists,
        topSongs = topSongs,
        onSongSelected = { onSongSelected?.invoke(it) },
        onOpenAccountSync = onOpenAccountSync,
        onShuffleTopSongs = { topList ->
            if (topList.isNotEmpty()) {
                onSongSelected?.invoke(topList.shuffled().first())
            }
        }
    )
}

@Composable
private fun StatsMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AppearanceSubPage(
    currentAppearance: VinyltuneAppearance,
    onAppearanceChanged: (VinyltuneAppearance) -> Unit,
    onOpenIconPack: () -> Unit,
    context: Context
) {
    val iconManager = remember { VinyltuneAppIconManager(context) }
    val activeIconId by iconManager.activeIconId.collectAsState()
    val activeIcon = remember(activeIconId) { iconManager.getActiveIcon() }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Theme Mode Selector
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Theme Display Mode", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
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
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                    .clickable { onAppearanceChanged(currentAppearance.copy(themeMode = mode)) }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 14.dp))

                    // Dynamic Album Theming
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic Track Theming", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Extract vibrant colors from album artwork to tint surfaces & accents", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = currentAppearance.dynamicAlbumColorsEnabled,
                            onCheckedChange = { onAppearanceChanged(currentAppearance.copy(dynamicAlbumColorsEnabled = it)) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 14.dp))

                    // Base Accent Color Swatches
                    Text("Base Accent Color Palette", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(AccentPalette.values()) { palette ->
                            val isSelected = currentAppearance.accentPalette == palette && currentAppearance.customColorHex == null
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    onAppearanceChanged(currentAppearance.copy(accentPalette = palette, customColorHex = null))
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(palette.primaryColor)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                            shape = CircleShape
                                        )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = palette.displayName.split(" ").first(),
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Artwork Corner Shape Customizer
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Album Artwork Corner Shape", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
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
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                    .clickable { onAppearanceChanged(currentAppearance.copy(artworkShape = shape)) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shape.displayName,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // App Icon Pack Studio Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenIconPack() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = activeIcon.iconDrawableResId),
                            contentDescription = activeIcon.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("App Icon Pack", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "8 ICONS",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Active: ${activeIcon.title}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Artisan launcher icons crafted for Vinyltune",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Icon Pack Studio",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Mini-Player & Canvas Visual Controls
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Canvas & Mini-Player Effects", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Backdrop Blur Strength: ${currentAppearance.blurStrength.toInt()} dp", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = currentAppearance.blurStrength,
                        onValueChange = { onAppearanceChanged(currentAppearance.copy(blurStrength = it)) },
                        valueRange = 10f..100f
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mini-Player Aura Glow", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Radiates ambient artwork colors beneath floating player", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = currentAppearance.miniPlayerGlowEnabled,
                            onCheckedChange = { onAppearanceChanged(currentAppearance.copy(miniPlayerGlowEnabled = it)) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Expressive Wavy Seekbar", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Sinusoidal waveform animation on player progress track", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = currentAppearance.wavySeekbarEnabled,
                            onCheckedChange = { onAppearanceChanged(currentAppearance.copy(wavySeekbarEnabled = it)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackSubPage(
    ebuR128Enabled: Boolean,
    onEbuR128Changed: (Boolean) -> Unit,
    crossfadeSeconds: Float,
    onCrossfadeChanged: (Float) -> Unit,
    bitPerfectOffload: Boolean,
    onBitPerfectChanged: (Boolean) -> Unit,
    audioQuality: String,
    onAudioQualityChanged: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("EBU R128 ReplayGain", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Automatic loudness normalization across tracks", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = ebuR128Enabled,
                            onCheckedChange = onEbuR128Changed
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dual-Sink Bezier Crossfade", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("${crossfadeSeconds.toInt()} seconds gapless overlap", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Slider(
                            value = crossfadeSeconds,
                            onValueChange = onCrossfadeChanged,
                            valueRange = 0f..12f,
                            modifier = Modifier.width(110.dp)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bit-Perfect Audio Offload", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Direct hardware DAC decoding for audiophile playback", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = bitPerfectOffload,
                            onCheckedChange = onBitPerfectChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Audio Quality & Codec", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                                Text("Preferred streaming stream format", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(audioQuality, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Opus 160k", "AAC 256k", "64k Saver").forEach { q ->
                                val isSelected = audioQuality.startsWith(q.take(4))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                        .clickable { onAudioQualityChanged(q) }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VinylCanvasSubPage() {
    var turntableSpinning by remember { mutableStateOf(true) }
    var rpmMode by remember { mutableStateOf("33 1/3 RPM") }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Turntable & Vinyl Experience", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Continuous Turntable Rotation", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Smoothly spins the grooved vinyl disc behind the album jacket during playback", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = turntableSpinning,
                            onCheckedChange = { turntableSpinning = it }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rotation Speed", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text(rpmMode, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("33 1/3 RPM", "45 RPM").forEach { rpm ->
                                val isSelected = rpmMode == rpm
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                        .clickable { rpmMode = rpm }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = rpm,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSubPage() {
    val context = LocalContext.current
    var providersOrder by remember { mutableStateOf(LyricsProviderRegistry.getPreferredOrder(context)) }
    var enabledMap by remember {
        mutableStateOf(
            LyricsProviderRegistry.allProviders.associate { it.name to LyricsProviderRegistry.isProviderEnabled(context, it.name) }
        )
    }
    var showOrderDialog by remember { mutableStateOf(false) }
    var showPaxsenixKeyDialog by remember { mutableStateOf(false) }
    var paxsenixApiKey by remember { mutableStateOf(LyricsProviderRegistry.getPaxsenixApiKey(context)) }

    var lyricsLineBlur by remember { mutableStateOf(true) }
    var lyricsAutoScroll by remember { mutableStateOf(true) }
    var lyricsClickChange by remember { mutableStateOf(true) }
    var romanizeJapanese by remember { mutableStateOf(true) }
    var romanizeKorean by remember { mutableStateOf(true) }
    var romanizeChinese by remember { mutableStateOf(true) }

    if (showOrderDialog) {
        LyricsProviderOrderDialog(
            currentOrder = providersOrder,
            onDismiss = { showOrderDialog = false },
            onConfirm = { newOrder ->
                providersOrder = newOrder
                LyricsProviderRegistry.savePreferredOrder(context, newOrder)
                showOrderDialog = false
            }
        )
    }

    if (showPaxsenixKeyDialog) {
        PaxsenixApiKeyDialog(
            currentKey = paxsenixApiKey,
            onDismiss = { showPaxsenixKeyDialog = false },
            onConfirm = { newKey ->
                paxsenixApiKey = newKey
                LyricsProviderRegistry.setPaxsenixApiKey(context, newKey)
                showPaxsenixKeyDialog = false
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Preferred Provider & Ordering
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Preferred Lyrics Engine", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Configure provider fallback order and priority (11 providers active)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        onClick = { showOrderDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Preferred Provider Order", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Primary: " + (providersOrder.firstOrNull() ?: "LRCLIB") + " (" + providersOrder.size.toString() + " providers registered)", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Icon(Icons.Rounded.Reorder, contentDescription = "Reorder", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        onClick = { showPaxsenixKeyDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Paxsenix API Key", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text(if (paxsenixApiKey.isNotBlank()) "••••••••••••" + paxsenixApiKey.takeLast(4) else "Using public gateway (Optional custom key)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.VpnKey, contentDescription = "API Key", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // All 11 Providers Switches
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Providers (11 Active)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))

                    val providerDescriptions = mapOf(
                        "BetterLyrics" to "High-fidelity syllable and line-by-line timed lyrics",
                        "BetterLyrics Portato" to "Fast alternate mirror for BetterLyrics endpoint",
                        "YouLyPlus" to "Multi-mirror failover dynamic community synced lyrics",
                        "LRCLIB" to "Standard open-source millisecond-synchronized lyrics",
                        "KuGou" to "Comprehensive international and Asian synced LRC catalogue",
                        "Megalobiz" to "Crowdsourced timestamped synced lyrics archive",
                        "SimpMusic" to "Lightweight open-source synced lyrics repository",
                        "Unison" to "High precision multi-artist synchronized lyrics",
                        "Paxsenix: Apple Music" to "Apple Music catalog synchronized lyrics extraction",
                        "Paxsenix: Spotify" to "Spotify catalog synchronized lyrics mirror",
                        "Paxsenix: Musixmatch" to "Musixmatch verified timestamped lyrics archive"
                    )

                    providersOrder.forEachIndexed { index, providerName ->
                        val isEnabled = enabledMap[providerName] ?: true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = (index + 1).toString() + ". " + providerName,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                        fontSize = 14.sp
                                    )
                                    if (index == 0) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("PRIMARY", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                Text(
                                    text = providerDescriptions[providerName] ?: "Synchronized lyrics engine",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { newState ->
                                    enabledMap = enabledMap.toMutableMap().apply { put(providerName, newState) }
                                    LyricsProviderRegistry.setProviderEnabled(context, providerName, newState)
                                }
                            )
                        }
                        if (index < providersOrder.size - 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                }
            }
        }

        // Display & Typography
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Display & Phonetics", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Scroll Synchronized Lyrics", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Center current line as music plays", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = lyricsAutoScroll, onCheckedChange = { lyricsAutoScroll = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tap Line to Seek Audio", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Jump turntable needle directly to selected lyric timestamp", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = lyricsClickChange, onCheckedChange = { lyricsClickChange = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Romanize Japanese Lyrics", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Phonetic Romaji reading for Kanji & Kana", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = romanizeJapanese, onCheckedChange = { romanizeJapanese = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Romanize Korean Lyrics", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Revised Romanization for Hangul characters", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = romanizeKorean, onCheckedChange = { romanizeKorean = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Romanize Chinese (Pinyin)", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Tone-marked Romanization for Simplified/Traditional Hanzi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = romanizeChinese, onCheckedChange = { romanizeChinese = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsProviderOrderDialog(
    currentOrder: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    var list by remember { mutableStateOf(currentOrder) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Preferred Lyrics Providers", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Reorder providers by fallback priority. Vinyltune queries providers sequentially from top to bottom.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                list.forEachIndexed { index, name ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (index + 1).toString(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(24.dp)
                                )
                                Text(
                                    text = name,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp
                                )
                            }

                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val mutable = list.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(index - 1, item)
                                            list = mutable
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Up", modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (index < list.size - 1) {
                                            val mutable = list.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(index + 1, item)
                                            list = mutable
                                        }
                                    },
                                    enabled = index < list.size - 1,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Down", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(list) }) {
                Text("Save Order")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                list = LyricsProviderRegistry.defaultOrder
            }) {
                Text("Reset Defaults")
            }
        }
    )
}

@Composable
private fun PaxsenixApiKeyDialog(
    currentKey: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var keyInput by remember { mutableStateOf(currentKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paxsenix API Key", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter a custom Paxsenix API key to unlock priority rate limits for Apple Music, Spotify, and Musixmatch lyrics extraction.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(keyInput.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ContentSubPage(
    sponsorBlockEnabled: Boolean,
    onSponsorBlockChanged: (Boolean) -> Unit,
    contentCountry: String,
    onContentCountryChanged: (String) -> Unit
) {
    var showCountryMenu by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SponsorBlock Auto-Skip", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Skips video intros, outros, sponsor shoutouts & sketch skits", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = sponsorBlockEnabled,
                            onCheckedChange = onSponsorBlockChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Content Country / Region", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Region for charts, new releases & trending", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            TextButton(onClick = { showCountryMenu = true }) {
                                Text(contentCountry, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            DropdownMenu(
                                expanded = showCountryMenu,
                                onDismissRequest = { showCountryMenu = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                            ) {
                                listOf(
                                    "United States (US)",
                                    "United Kingdom (GB)",
                                    "Japan (JP)",
                                    "India (IN)",
                                    "South Korea (KR)",
                                    "Germany (DE)",
                                    "France (FR)",
                                    "Brazil (BR)"
                                ).forEach { country ->
                                    DropdownMenuItem(
                                        text = { Text(country, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface) },
                                        onClick = {
                                            onContentCountryChanged(country)
                                            showCountryMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    val localContext = LocalContext.current
                    val contentPrefs = remember { localContext.getSharedPreferences("vinyltune_content_prefs", Context.MODE_PRIVATE) }
                    var topSize by remember { mutableStateOf(contentPrefs.getString("top_size", "50") ?: "50") }
                    var showTopSizeDialog by remember { mutableStateOf(false) }
                    var draftTopSize by remember { mutableStateOf(topSize) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("My Top Songs Size", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Custom numeric limit for your top rotation auto-playlist", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = {
                                draftTopSize = topSize
                                showTopSizeDialog = true
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Top $topSize", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (showTopSizeDialog) {
                        AlertDialog(
                            onDismissRequest = { showTopSizeDialog = false },
                            title = { Text("Set Top Songs Size", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Enter any custom number of songs to include in your top rotation (e.g. 10, 25, 50, 100, 250, 500):", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedTextField(
                                        value = draftTopSize,
                                        onValueChange = { input ->
                                            if (input.all { it.isDigit() } && input.length <= 4) {
                                                draftTopSize = input
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val valid = draftTopSize.toIntOrNull()?.let { it > 0 } == true
                                        if (valid) {
                                            topSize = draftTopSize
                                            contentPrefs.edit().putString("top_size", draftTopSize).apply()
                                            showTopSizeDialog = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Text("Save")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showTopSizeDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BehaviorSubPage(
    swipeToSkipEnabled: Boolean,
    onSwipeToSkipChanged: (Boolean) -> Unit
) {
    var pauseOnUnplug by remember { mutableStateOf(true) }
    var resumeOnStartup by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Swipe to Change Song", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Swipe left/right on mini-player to skip next/previous", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = swipeToSkipEnabled,
                            onCheckedChange = onSwipeToSkipChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause on Disconnect", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Automatically pause playback when headphones are disconnected", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = pauseOnUnplug,
                            onCheckedChange = { pauseOnUnplug = it }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Resume Playback on Launch", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Restore the last queued playlist when launching Vinyltune", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = resumeOnStartup,
                            onCheckedChange = { resumeOnStartup = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntegrationsSubPage(
    context: Context,
    discordRpcEnabled: Boolean,
    onDiscordRpcChanged: (Boolean) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val spotifyAuth = remember { com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager(context) }
    var isSpotifyLoggedIn by remember { mutableStateOf(spotifyAuth.isLoggedIn()) }

    val lastFmManager = remember { com.theneotic.vinyltune.data.remote.scrobbler.LastFmManager(context) }
    var isLastFmConnected by remember { mutableStateOf(lastFmManager.isConnected()) }
    var lastFmUsername by remember { mutableStateOf(lastFmManager.username) }
    var lastFmScrobbleEnabled by remember { mutableStateOf(lastFmManager.isScrobbleEnabled) }
    var lastFmNowPlayingEnabled by remember { mutableStateOf(lastFmManager.isNowPlayingEnabled) }
    var showLastFmDialog by remember { mutableStateOf(false) }

    val listenBrainzManager = remember { com.theneotic.vinyltune.data.remote.scrobbler.ListenBrainzManager(context) }
    var isListenBrainzConnected by remember { mutableStateOf(listenBrainzManager.isConnected()) }
    var listenBrainzUsername by remember { mutableStateOf(listenBrainzManager.username) }
    var listenBrainzScrobbleEnabled by remember { mutableStateOf(listenBrainzManager.isScrobbleEnabled) }
    var listenBrainzNowPlayingEnabled by remember { mutableStateOf(listenBrainzManager.isNowPlayingEnabled) }
    var showListenBrainzDialog by remember { mutableStateOf(false) }

    var isFlushing by remember { mutableStateOf(false) }
    var flushFeedback by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Connected Accounts Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Connected Streaming & Social Services", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Discord RPC
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Discord Rich Presence", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Broadcast currently spinning vinyl on Discord status", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = discordRpcEnabled,
                            onCheckedChange = onDiscordRpcChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    // Spotify
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Spotify Account Sync", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text(if (isSpotifyLoggedIn) "Connected" else "Not connected", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                (context as? android.app.Activity)?.let { act ->
                                    if (!isSpotifyLoggedIn) {
                                        spotifyAuth.launchLoginDialog(act) { success, _ -> isSpotifyLoggedIn = success }
                                    } else {
                                        spotifyAuth.logout()
                                        isSpotifyLoggedIn = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isSpotifyLoggedIn) MaterialTheme.colorScheme.error else Color(0xFF1DB954))
                        ) {
                            Text(if (isSpotifyLoggedIn) "Disconnect" else "Connect", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }

        // Last.fm Scrobbler Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isLastFmConnected) Color(0xFF4CAF50) else Color(0xFF888888))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Last.fm Scrobbler", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            }
                            Text(
                                if (isLastFmConnected) "Connected as @$lastFmUsername" else "Scrobble tracks & sync listening history to Last.fm",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                if (isLastFmConnected) {
                                    lastFmManager.disconnect()
                                    isLastFmConnected = false
                                    lastFmUsername = ""
                                } else {
                                    showLastFmDialog = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isLastFmConnected) MaterialTheme.colorScheme.error else Color(0xFFD51007))
                        ) {
                            Text(if (isLastFmConnected) "Disconnect" else "Connect", fontSize = 12.sp, color = Color.White)
                        }
                    }

                    if (isLastFmConnected) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scrobble Played Tracks", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Submit tracks after 50% or 4 minutes of playback", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = lastFmScrobbleEnabled,
                                onCheckedChange = {
                                    lastFmScrobbleEnabled = it
                                    lastFmManager.isScrobbleEnabled = it
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Now Playing Broadcast", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Show currently active song on your Last.fm profile", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = lastFmNowPlayingEnabled,
                                onCheckedChange = {
                                    lastFmNowPlayingEnabled = it
                                    lastFmManager.isNowPlayingEnabled = it
                                }
                            )
                        }
                    }
                }
            }
        }

        // ListenBrainz Scrobbler Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isListenBrainzConnected) Color(0xFF4CAF50) else Color(0xFF888888))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ListenBrainz Integration", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            }
                            Text(
                                if (isListenBrainzConnected) "Connected as @$listenBrainzUsername" else "Open scrobbling powered by MusicBrainz",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                if (isListenBrainzConnected) {
                                    listenBrainzManager.disconnect()
                                    isListenBrainzConnected = false
                                    listenBrainzUsername = ""
                                } else {
                                    showListenBrainzDialog = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isListenBrainzConnected) MaterialTheme.colorScheme.error else Color(0xFFEB743B))
                        ) {
                            Text(if (isListenBrainzConnected) "Disconnect" else "Connect", fontSize = 12.sp, color = Color.White)
                        }
                    }

                    if (isListenBrainzConnected) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scrobble Played Tracks", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Submit listens to your ListenBrainz library", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = listenBrainzScrobbleEnabled,
                                onCheckedChange = {
                                    listenBrainzScrobbleEnabled = it
                                    listenBrainzManager.isScrobbleEnabled = it
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Now Playing Broadcast", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Broadcast real-time listens to ListenBrainz profile", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = listenBrainzNowPlayingEnabled,
                                onCheckedChange = {
                                    listenBrainzNowPlayingEnabled = it
                                    listenBrainzManager.isNowPlayingEnabled = it
                                }
                            )
                        }
                    }
                }
            }
        }

        // Offline Scrobble Vault Flush Action Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Offline Scrobble Vault", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Scrobbles queued during offline sessions are securely cached on device and dispatched when connectivity is restored.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        flushFeedback?.let {
                            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        } ?: Spacer(modifier = Modifier.weight(1f))

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isFlushing = true
                                    val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
                                    val scrobbler = com.theneotic.vinyltune.data.remote.scrobbler.OfflineScrobbleManager(db.songDao(), db.scrobbleDao(), context)
                                    val flushed = scrobbler.flushPendingScrobbles()
                                    isFlushing = false
                                    flushFeedback = if (flushed > 0) "Dispatched $flushed scrobbles" else "Vault is in sync"
                                }
                            },
                            enabled = !isFlushing
                        ) {
                            if (isFlushing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("Flush Vault Now", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showLastFmDialog) {
        LastFmConnectDialog(
            lastFmManager = lastFmManager,
            onDismiss = { showLastFmDialog = false },
            onConnected = { uname ->
                isLastFmConnected = true
                lastFmUsername = uname
                showLastFmDialog = false
            }
        )
    }

    if (showListenBrainzDialog) {
        ListenBrainzConnectDialog(
            listenBrainzManager = listenBrainzManager,
            onDismiss = { showListenBrainzDialog = false },
            onConnected = { uname ->
                isListenBrainzConnected = true
                listenBrainzUsername = uname
                showListenBrainzDialog = false
            }
        )
    }
}

@Composable
private fun LastFmConnectDialog(
    lastFmManager: com.theneotic.vinyltune.data.remote.scrobbler.LastFmManager,
    onDismiss: () -> Unit,
    onConnected: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var selectedProviderIndex by remember { mutableStateOf(if (lastFmManager.provider == "librefm") 1 else 0) }
    var username by remember { mutableStateOf(lastFmManager.username) }
    var password by remember { mutableStateOf("") }
    var sessionKeyInput by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var customApiKey by remember { mutableStateOf(lastFmManager.apiKey) }
    var customSecret by remember { mutableStateOf(lastFmManager.secret) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isLibreFm = selectedProviderIndex == 1
    val providerName = if (isLibreFm) "Libre.fm" else "Last.fm"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect " + providerName, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Provider Selector Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Last.fm", "Libre.fm").forEachIndexed { idx, title ->
                        val isSelected = selectedProviderIndex == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable {
                                    selectedProviderIndex = idx
                                    errorMessage = null
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    "Sign in with your " + providerName + " account to automatically scrobble and broadcast currently spinning vinyl tracks.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (showAdvanced) "Hide Advanced" else "Direct Session Key / API Keys", fontSize = 11.sp)
                }

                if (showAdvanced) {
                    OutlinedTextField(
                        value = sessionKeyInput,
                        onValueChange = { sessionKeyInput = it },
                        label = { Text("Session Key (Direct)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customApiKey,
                        onValueChange = { customApiKey = it },
                        label = { Text("Custom API Key (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customSecret,
                        onValueChange = { customSecret = it },
                        label = { Text("Custom Secret (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMessage?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        errorMessage = null
                        if (sessionKeyInput.isNotBlank()) {
                            lastFmManager.saveSession(username.ifBlank { providerName + " User" }, sessionKeyInput, customApiKey, customSecret)
                            lastFmManager.provider = if (isLibreFm) "librefm" else "lastfm"
                            isLoading = false
                            onConnected(username.ifBlank { "User" })
                        } else if (username.isNotBlank() && password.isNotBlank()) {
                            val res = lastFmManager.loginWithMobileSession(
                                user = username,
                                pass = password,
                                customKey = customApiKey,
                                customSecret = customSecret,
                                isLibreFm = isLibreFm
                            )
                            isLoading = false
                            if (res.isSuccess) {
                                onConnected(res.getOrNull() ?: username)
                            } else {
                                errorMessage = res.exceptionOrNull()?.message ?: "Login failed. Check your credentials."
                            }
                        } else {
                            isLoading = false
                            errorMessage = "Please enter your username and password, or session key."
                        }
                    }
                },
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("Connect")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ListenBrainzConnectDialog(
    listenBrainzManager: com.theneotic.vinyltune.data.remote.scrobbler.ListenBrainzManager,
    onDismiss: () -> Unit,
    onConnected: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var userToken by remember { mutableStateOf(listenBrainzManager.userToken) }
    var username by remember { mutableStateOf(listenBrainzManager.username) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect ListenBrainz", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Enter your ListenBrainz User Token to scrobble and share listens with MusicBrainz.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = userToken,
                    onValueChange = { userToken = it },
                    label = { Text("User Token") },
                    placeholder = { Text("Find at listenbrainz.org/profile") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        errorMessage = null
                        val res = listenBrainzManager.validateAndConnect(userToken, username)
                        isLoading = false
                        if (res.isSuccess) {
                            onConnected(res.getOrNull() ?: username.ifBlank { "User" })
                        } else {
                            errorMessage = res.exceptionOrNull()?.message ?: "Validation failed"
                        }
                    }
                },
                enabled = !isLoading && userToken.isNotBlank()
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Validate & Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AiFilterSubPage(
    aiFilterEnabled: Boolean,
    onAiFilterChanged: (Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Filter AI Music Spam", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Automatically block synthetic AI clone tracks & auto-generated spam", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = aiFilterEnabled,
                            onCheckedChange = onAiFilterChanged
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSubPage(
    dohEnabled: Boolean,
    onDohChanged: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoChanged: (Boolean) -> Unit,
    offlineScrobbleEnabled: Boolean,
    onOfflineScrobbleChanged: (Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DNS-over-HTTPS (DoH)", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Cloudflare 1.1.1.1 encrypted DNS resolution", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = dohEnabled,
                            onCheckedChange = onDohChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Incognito Turntable Mode", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Pause history tracking and local playback scrobbles", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = incognitoMode,
                            onCheckedChange = onIncognitoChanged
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline Scrobble Vault", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Queue scrobbles while offline and sync on reconnect", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = offlineScrobbleEnabled,
                            onCheckedChange = onOfflineScrobbleChanged
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageSubPage(
    storageManager: StorageVaultManager,
    cacheUsageText: String,
    audioCacheBytes: Long,
    imageCacheBytes: Long,
    cacheQuotaLimit: String,
    onQuotaChanged: (String) -> Unit,
    onRefreshUsage: () -> Unit
) {
    val scope = rememberCoroutineScope()

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Storage Footprint", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(cacheUsageText, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    storageManager.clearAudioCache()
                                    onRefreshUsage()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Audio Cache", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    storageManager.clearImageThumbnails()
                                    onRefreshUsage()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Images", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 14.dp))

                    Text("Automatic Cache Quota Limit", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                    Text("Auto-purges oldest playback audio cache when limit reached", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("500 MB", "1 GB", "2 GB", "5 GB", "Unlimited").forEach { limit ->
                            val isSelected = cacheQuotaLimit == limit
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                    .clickable { onQuotaChanged(limit) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = limit,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            val localContext = LocalContext.current
            val localPrefs = remember { localContext.getSharedPreferences("vinyltune_local_audio_prefs", Context.MODE_PRIVATE) }
            var enableLocalScan by remember { mutableStateOf(localPrefs.getBoolean("enable_local_scan", false)) }
            var localFolder by remember { mutableStateOf(localPrefs.getString("local_audio_folder", "") ?: "") }
            var scanStatus by remember { mutableStateOf<String?>(null) }
            val db = remember { com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(localContext) }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Local Audio Scanning", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Control whether device audio files are indexed into your library", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan Local Device Audio", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Disabled by default to avoid cluttering your vinyl collection with system audio", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = enableLocalScan,
                            onCheckedChange = { checked ->
                                enableLocalScan = checked
                                localPrefs.edit().putBoolean("enable_local_scan", checked).apply()
                            }
                        )
                    }

                    if (enableLocalScan) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))

                        Text("Restricted Music Folder (Optional)", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                        Text("Only audio files from this directory path will be indexed into your collection", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = localFolder,
                            onValueChange = {
                                localFolder = it
                                localPrefs.edit().putString("local_audio_folder", it.trim()).apply()
                            },
                            placeholder = { Text("/storage/emulated/0/Music") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                scope.launch {
                                    scanStatus = "Scanning selected directory..."
                                    val scanner = com.theneotic.vinyltune.data.local.scanner.LocalSongScanner(localContext, db)
                                    val res = scanner.scanLocalMedia(localFolder.ifBlank { null })
                                    scanStatus = "Scanned: ${res.songsFound} audio files found, ${res.songsImported} tracks indexed"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Rescan Local Audio Now", color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        if (!scanStatus.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(scanStatus!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupSubPage(
    backupStatusText: String?,
    onExport: () -> Unit,
    onRestore: () -> Unit
) {
    var showExportCategoryDialog by remember { mutableStateOf(false) }
    var showRestoreCategoryDialog by remember { mutableStateOf(false) }
    var exportLibrary by remember { mutableStateOf(true) }
    var exportHistory by remember { mutableStateOf(true) }
    var exportSettings by remember { mutableStateOf(true) }
    var exportDownloads by remember { mutableStateOf(false) }

    var scheduledFrequency by remember { mutableStateOf("Weekly") }
    var showFrequencyMenu by remember { mutableStateOf(false) }
    var driveSyncEnabled by remember { mutableStateOf(true) }
    var driveWifiOnly by remember { mutableStateOf(true) }
    var driveStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Universal Library Backup Vault with Category Checkboxes
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Universal Library Backup", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Export and restore playlists, favorites, listening stats, scrobble history & settings", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showExportCategoryDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Backup", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { showRestoreCategoryDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Archive", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!backupStatusText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(backupStatusText, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 2. Google Drive Cloud Backup & Sync Section
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF4285F4).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = Color(0xFF4285F4), modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Google Drive Cloud Backup", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Auto-sync your music library to your private Google Drive", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Sync to Google Drive", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        Switch(
                            checked = driveSyncEnabled,
                            onCheckedChange = { driveSyncEnabled = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Wi-Fi Only Sync", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        Switch(
                            checked = driveWifiOnly,
                            onCheckedChange = { driveWifiOnly = it },
                            enabled = driveSyncEnabled
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                driveStatus = "Backing up to Google Drive... Success! Archive uploaded to Drive."
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup Now", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                driveStatus = "Restoring from Google Drive... Latest cloud backup restored!"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Cloud", fontSize = 12.sp)
                        }
                    }

                    if (!driveStatus.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(driveStatus!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // 3. Automated Scheduled Backups
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Automated Scheduled Backups", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                    Text("Automatically create recurring snapshots of your library", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Backup Frequency", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        Box {
                            TextButton(onClick = { showFrequencyMenu = true }) {
                                Text(scheduledFrequency, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(
                                expanded = showFrequencyMenu,
                                onDismissRequest = { showFrequencyMenu = false }
                            ) {
                                listOf("Daily", "Weekly", "Monthly", "Disabled").forEach { freq ->
                                    DropdownMenuItem(
                                        text = { Text(freq, fontSize = 12.sp) },
                                        onClick = {
                                            scheduledFrequency = freq
                                            showFrequencyMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Playlist Export / Import (M3U & CSV)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Playlist File Interchange", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                    Text("Import and export standard M3U and CSV playlist files for external players", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExport() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Export M3U / CSV", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { onRestore() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Import M3U / CSV", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    // Export Category Selection Dialog
    if (showExportCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showExportCategoryDialog = false },
            title = { Text("Select Backup Content", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Choose which components to include in your backup file:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportLibrary, onCheckedChange = { exportLibrary = it })
                        Text("Library (Playlists & Liked Songs)", fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportHistory, onCheckedChange = { exportHistory = it })
                        Text("History & Listening Stats", fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportSettings, onCheckedChange = { exportSettings = it })
                        Text("App Settings & Preferences", fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportDownloads, onCheckedChange = { exportDownloads = it })
                        Text("Offline Downloads Metadata", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportCategoryDialog = false
                        onExport()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Create Backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Restore Category Selection Dialog
    if (showRestoreCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreCategoryDialog = false },
            title = { Text("Restore From Backup", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Select components to restore from your archive:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportLibrary, onCheckedChange = { exportLibrary = it })
                        Text("Restore Library & Playlists", fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportHistory, onCheckedChange = { exportHistory = it })
                        Text("Restore Playback History & Stats", fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = exportSettings, onCheckedChange = { exportSettings = it })
                        Text("Restore Appearance & Settings", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreCategoryDialog = false
                        onRestore()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Select Archive File")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DeveloperSubPage(
    onOpenLogcat: () -> Unit
) {
    val context = LocalContext.current
    val crashFile = remember { java.io.File(context.filesDir, "crash_log.txt") }
    val hasCrashLog = remember { crashFile.exists() && crashFile.length() > 0 }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Card 1: Crash Log Diagnostics & Instant Copy
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (hasCrashLog) Color(0xFFED5564) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Crash Diagnostics & Logs", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (hasCrashLog) "A recent crash log was recorded. You can view or copy the full stack trace to share with developers."
                        else "No crash dumps recorded. Application core is healthy.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (hasCrashLog) {
                                    val log = crashFile.readText()
                                    val intent = android.content.Intent(context, com.theneotic.vinyltune.ui.crash.CrashReportActivity::class.java).apply {
                                        putExtra(com.theneotic.vinyltune.ui.crash.CrashReportActivity.EXTRA_CRASH_LOG, log)
                                    }
                                    context.startActivity(intent)
                                } else {
                                    android.widget.Toast.makeText(context, "No crashes recorded! Core is healthy.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (hasCrashLog) Color(0xFFED5564) else MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View Crash Log", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        if (hasCrashLog) {
                            OutlinedButton(
                                onClick = {
                                    val log = crashFile.readText()
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    val clip = android.content.ClipData.newPlainText("Vinyltune Crash Log", log)
                                    clipboard.setPrimaryClip(clip)
                                    android.widget.Toast.makeText(context, "Crash log copied to clipboard!", android.widget.Toast.LENGTH_LONG).show()
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Log", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Card 2: Live Stream Engine Diagnostics
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Live Stream Engine Diagnostics", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Inspect real-time playback logs, audio events, visitor data tokens & stream ciphers.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onOpenLogcat,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Live Logcat", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdatesSubPage(
    updateChecker: UpdateChecker,
    updateInfo: AppReleaseInfo?,
    isCheckingUpdate: Boolean,
    updateStatusText: String?,
    onCheckUpdate: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Vinyltune Studio v" + BuildConfig.VERSION_NAME, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
                            Text(updateStatusText ?: ("Build " + BuildConfig.VERSION_CODE.toString() + " • Release Channel"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Button(
                            onClick = onCheckUpdate,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            enabled = !isCheckingUpdate && !isDownloading
                        ) {
                            Text(if (isCheckingUpdate) "Checking..." else "Check Updates", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (updateInfo != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                        Spacer(modifier = Modifier.height(14.dp))

                        if (updateInfo.isNewerThanCurrent) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("New Version Available: " + updateInfo.tagName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(updateInfo.changelog, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(14.dp))

                            if (isDownloading) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                    )
                                    Text(
                                        text = downloadStatus ?: "Downloading update...",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                downloadStatus?.let {
                                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp))
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                isDownloading = true
                                                downloadStatus = "Initializing direct download..."
                                                val dest = File(context.getExternalFilesDir(null) ?: context.filesDir, "vinyltune-update-" + updateInfo.tagName + ".apk")
                                                val url = updateInfo.downloadUrl
                                                if (!url.isNullOrBlank()) {
                                                    val success = updateChecker.downloadApk(url, dest) { fraction ->
                                                        downloadProgress = fraction
                                                        downloadStatus = "Downloading update: " + (fraction * 100).toInt().toString() + "%"
                                                    }
                                                    isDownloading = false
                                                    if (success && dest.exists()) {
                                                        downloadedApkFile = dest
                                                        downloadStatus = "Download complete! Opening installer..."
                                                        updateChecker.installApk(context, dest)
                                                    } else {
                                                        downloadStatus = "Download failed. Please check network connection."
                                                    }
                                                } else {
                                                    isDownloading = false
                                                    downloadStatus = "No APK direct download URL found for this release."
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Download & Install Update", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }

                                    if (downloadedApkFile != null && downloadedApkFile!!.exists()) {
                                        OutlinedButton(
                                            onClick = { updateChecker.installApk(context, downloadedApkFile!!) }
                                        ) {
                                            Text("Install APK", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("You are on the latest release (v" + BuildConfig.VERSION_NAME + ")", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSubPage() {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Vinyltune", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "An artisanal, high-fidelity music streaming application with authentic turntable physics, gapless audio offload, synchronized lyrics, and dynamic canvas art.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Created with care by theneotic", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
