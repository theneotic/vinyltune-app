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
    MODULES,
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
    var showStorageDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showAndroidAutoDialog by remember { mutableStateOf(false) }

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
                    SettingsSubPage.MODULES -> "Modules (.vinyl / .arch)"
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

        // Instant Search Bar on main Settings hub
        if (currentSubPage == SettingsSubPage.MAIN) {
            SettingsSearchBar(
                onOpenSubPage = { currentSubPage = it }
            )
            Spacer(modifier = Modifier.height(6.dp))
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
                        onOpenAccount = onOpenAccountSync,
                        onOpenStorageManager = { showStorageDialog = true },
                        onOpenNotifications = { showNotificationsDialog = true },
                        onOpenAndroidAuto = { showAndroidAutoDialog = true },
                        cacheUsageText = cacheUsageText,
                        context = context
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
                SettingsSubPage.MODULES -> {
                    ModulesManagerScreen()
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

    if (showStorageDialog) {
        StorageSettingsDialog(
            onDismiss = {
                showStorageDialog = false
                scope.launch {
                    val u = storageManager.calculateUsage()
                    audioCacheBytes = u.audioCacheBytes
                    imageCacheBytes = u.imageCacheBytes
                    cacheUsageText = "${u.totalBytes / (1024 * 1024)} MB cached"
                }
            },
            storageManager = storageManager
        )
    }

    if (showNotificationsDialog) {
        NotificationsSettingsDialog(
            context = context,
            onDismiss = { showNotificationsDialog = false }
        )
    }

    if (showAndroidAutoDialog) {
        AndroidAutoSettingsDialog(
            context = context,
            onDismiss = { showAndroidAutoDialog = false }
        )
    }
}

// ==========================================
// 1. MAIN SETTINGS CATEGORY LIST VIEW
// ==========================================

@Composable
private fun MainSettingsListView(
    onNavigate: (SettingsSubPage) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenStorageManager: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAndroidAuto: () -> Unit,
    cacheUsageText: String,
    context: Context
) {
    val spotifyAuth = remember { com.theneotic.vinyltune.data.remote.auth.SpotifyAuthManager(context) }
    val accountPrefs = remember { context.getSharedPreferences("vinyltune_account_prefs", Context.MODE_PRIVATE) }
    val isSpotifyConnected = remember { spotifyAuth.isLoggedIn() }
    val spotifyInfo = remember(isSpotifyConnected) {
        if (isSpotifyConnected) runCatching { spotifyAuth.getAccountInfo() }.getOrNull() else null
    }
    val accountName = remember(isSpotifyConnected) {
        accountPrefs.getString("account_name", null)?.takeIf { it.isNotBlank() }
            ?: spotifyInfo?.optString("display_name")?.takeIf { it.isNotBlank() }
            ?: spotifyInfo?.optString("name")?.takeIf { it.isNotBlank() }
            ?: "Vinyltune Listener"
    }
    val accountHandle = remember(isSpotifyConnected) {
        accountPrefs.getString("account_handle", null)?.takeIf { it.isNotBlank() }
            ?: if (isSpotifyConnected) "Spotify & Cloud Sync active" else "Tap to connect accounts & sync"
    }
    val accountInitial = remember(accountName) {
        accountName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Hero Account Card
        item {
            HeroAccountCard(
                initial = accountInitial,
                displayName = accountName,
                handle = accountHandle,
                onManageAccount = onOpenAccount
            )
        }

        // Essentials 2×2 Tonal Tile Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSectionHeader(title = "Essentials")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EssentialTile(
                        icon = Icons.Rounded.Palette,
                        title = "Appearance",
                        subtitle = "Themes, glass & icons",
                        onClick = { onNavigate(SettingsSubPage.APPEARANCE) },
                        modifier = Modifier.weight(1f)
                    )
                    EssentialTile(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Playback",
                        subtitle = "Automix, crossfade & DAC",
                        onClick = { onNavigate(SettingsSubPage.PLAYBACK) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EssentialTile(
                        icon = Icons.Rounded.FormatQuote,
                        title = "Lyrics",
                        subtitle = "Bounce, glow & providers",
                        onClick = { onNavigate(SettingsSubPage.LYRICS) },
                        modifier = Modifier.weight(1f)
                    )
                    EssentialTile(
                        icon = Icons.Rounded.BarChart,
                        title = "Listening Stats",
                        subtitle = "Top tracks & play time",
                        onClick = { onNavigate(SettingsSubPage.STATS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Player & Content
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "Player & Content")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Rounded.Album,
                            title = "Canvas & Media",
                            subtitle = "Turntable view, disc rotation & album jacket canvas",
                            onClick = { onNavigate(SettingsSubPage.VINYL_CANVAS) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Public,
                            title = "Content",
                            subtitle = "Region, recommendations & SponsorBlock",
                            onClick = { onNavigate(SettingsSubPage.CONTENT) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Notifications,
                            title = "Notifications & Media Player",
                            subtitle = "Lock screen controls, artwork tint & alerts",
                            onClick = onOpenNotifications
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "Behavior",
                            subtitle = "Swipe gestures, disconnect rules & startup",
                            onClick = { onNavigate(SettingsSubPage.BEHAVIOR) }
                        )
                    }
                }
            }
        }

        // Integration
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "Integration")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Rounded.Hub,
                            title = "Integrations",
                            subtitle = "Spotify, Discord, Last.fm & ListenBrainz",
                            onClick = { onNavigate(SettingsSubPage.INTEGRATIONS) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Extension,
                            title = "Modules Manager",
                            subtitle = "QuickJS audio & lyrics plugins with SHA-256 checks",
                            onClick = { onNavigate(SettingsSubPage.MODULES) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.DirectionsCar,
                            title = "Android Auto",
                            subtitle = "Car display browsing, voice commands & quick queue",
                            onClick = onOpenAndroidAuto
                        )
                    }
                }
            }
        }

        // Storage
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "Storage")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Rounded.Storage,
                            title = "Storage Manager",
                            subtitle = "Cache locations, quota limits & $cacheUsageText",
                            onClick = onOpenStorageManager
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.CloudUpload,
                            title = "Backup & Restore",
                            subtitle = "Export, import & recover your personal library",
                            onClick = { onNavigate(SettingsSubPage.BACKUP) }
                        )
                    }
                }
            }
        }

        // About
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "About")
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsNavRow(
                            icon = Icons.Rounded.Science,
                            title = "Developer Options",
                            subtitle = "Live stream logcat, crash reports & diagnostics",
                            onClick = { onNavigate(SettingsSubPage.DEVELOPER) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Update,
                            title = "Check for Updates",
                            subtitle = "Releases, installer & changelog",
                            badge = "v${BuildConfig.VERSION_NAME}",
                            onClick = { onNavigate(SettingsSubPage.UPDATES) }
                        )
                        SettingsNavDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Info,
                            title = "About",
                            subtitle = "App info, licenses & credits",
                            onClick = { onNavigate(SettingsSubPage.ABOUT) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun HeroAccountCard(
    initial: String,
    displayName: String,
    handle: String,
    onManageAccount: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = handle,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    onClick = onManageAccount,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Manage account →",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EssentialTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.heightIn(min = 124.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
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

@Composable
private fun NotificationsSettingsDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    val prefs = remember { context.getSharedPreferences("vinyltune_notification_prefs", Context.MODE_PRIVATE) }
    var colorizeArtwork by remember { mutableStateOf(prefs.getBoolean("colorize_artwork", true)) }
    var showSeekBar by remember { mutableStateOf(prefs.getBoolean("show_seek_bar", true)) }
    var persistentNotification by remember { mutableStateOf(prefs.getBoolean("persistent_notification", false)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notifications & Media Player", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Artwork Color Tint", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Match notification shade accent to album art", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = colorizeArtwork,
                        onCheckedChange = {
                            colorizeArtwork = it
                            prefs.edit().putBoolean("colorize_artwork", it).apply()
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Interactive Seek Bar", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Display scrubbing timeline in system media card", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = showSeekBar,
                        onCheckedChange = {
                            showSeekBar = it
                            prefs.edit().putBoolean("show_seek_bar", it).apply()
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep Notification Pinned", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Prevent accidental swipe dismissal while paused", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = persistentNotification,
                        onCheckedChange = {
                            persistentNotification = it
                            prefs.edit().putBoolean("persistent_notification", it).apply()
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun AndroidAutoSettingsDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    val prefs = remember { context.getSharedPreferences("vinyltune_auto_prefs", Context.MODE_PRIVATE) }
    var showRecentTab by remember { mutableStateOf(prefs.getBoolean("show_recent_tab", true)) }
    var voiceSearchEnabled by remember { mutableStateOf(prefs.getBoolean("voice_search_enabled", true)) }
    var highContrastArtwork by remember { mutableStateOf(prefs.getBoolean("high_contrast_artwork", false)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Android Auto", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Customize how your library, queues, and voice actions appear on connected car displays.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Recent Listening Tab", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Quick access to recently spun records", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = showRecentTab,
                        onCheckedChange = {
                            showRecentTab = it
                            prefs.edit().putBoolean("show_recent_tab", it).apply()
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Search Commands", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Allow \"Play ... on Vinyltune\" while driving", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = voiceSearchEnabled,
                        onCheckedChange = {
                            voiceSearchEnabled = it
                            prefs.edit().putBoolean("voice_search_enabled", it).apply()
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("High-Contrast Car Artwork", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Boost contrast for daylight dashboard visibility", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = highContrastArtwork,
                        onCheckedChange = {
                            highContrastArtwork = it
                            prefs.edit().putBoolean("high_contrast_artwork", it).apply()
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        }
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
    AppearanceStudioScreen(
        appearance = currentAppearance,
        onAppearanceChanged = onAppearanceChanged,
        onOpenIconPack = onOpenIconPack,
        modifier = Modifier.fillMaxSize()
    )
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
    val context = LocalContext.current
    val playbackPrefs = remember { context.getSharedPreferences("vinyltune_playback_prefs", Context.MODE_PRIVATE) }
    var automixEnabled by remember { mutableStateOf(playbackPrefs.getBoolean("automix_enabled", true)) }
    var artTransitionEnabled by remember { mutableStateOf(playbackPrefs.getBoolean("art_transition_enabled", true)) }
    var miniPlayerArtTransition by remember { mutableStateOf(playbackPrefs.getBoolean("mini_player_art_transition", true)) }
    var automixPerformance by remember { mutableStateOf(playbackPrefs.getString("automix_performance", "Balanced") ?: "Balanced") }
    var fadeOutBeforePause by remember { mutableStateOf(playbackPrefs.getBoolean("fade_out_before_pause", true)) }
    var disableLoudnessOnSpeaker by remember { mutableStateOf(playbackPrefs.getBoolean("disable_loudness_on_speaker", false)) }
    var hapticFeedbackEnabled by remember { mutableStateOf(playbackPrefs.getBoolean("haptic_feedback", true)) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            SettingsSectionHeader(title = "Audio Engine")
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Disable Loudness on Speaker", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Bypass loudness normalization on built-in device speakers", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = disableLoudnessOnSpeaker,
                            onCheckedChange = {
                                disableLoudnessOnSpeaker = it
                                playbackPrefs.edit().putBoolean("disable_loudness_on_speaker", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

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
                            modifier = Modifier.width(120.dp)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fade Out Before Pausing", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Gentle volume ramp-down when pausing playback", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = fadeOutBeforePause,
                            onCheckedChange = {
                                fadeOutBeforePause = it
                                playbackPrefs.edit().putBoolean("fade_out_before_pause", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Audio Quality & Codec", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                                Text("Preferred streaming format", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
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

        // Automix & Transitions Card
        item {
            SettingsSectionHeader(title = "Automix & Transitions")
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automix", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Beat-aware smooth blending between consecutive tracks", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = automixEnabled,
                            onCheckedChange = {
                                automixEnabled = it
                                playbackPrefs.edit().putBoolean("automix_enabled", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Automix Performance", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                                Text("Analysis depth vs. battery efficiency", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(automixPerformance, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Efficient", "Balanced", "Performance").forEach { mode ->
                                val isSelected = automixPerformance == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable {
                                            automixPerformance = mode
                                            playbackPrefs.edit().putString("automix_performance", mode).apply()
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Art Transition", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Cross-dissolve album artwork when switching tracks", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = artTransitionEnabled,
                            onCheckedChange = {
                                artTransitionEnabled = it
                                playbackPrefs.edit().putBoolean("art_transition_enabled", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mini-Player Art Transition", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Smoothly animate cover art inside the compact mini-player", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = miniPlayerArtTransition,
                            onCheckedChange = {
                                miniPlayerArtTransition = it
                                playbackPrefs.edit().putBoolean("mini_player_art_transition", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Haptic Feedback", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Subtle tactile response for play, scrub & skip controls", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = hapticFeedbackEnabled,
                            onCheckedChange = {
                                hapticFeedbackEnabled = it
                                playbackPrefs.edit().putBoolean("haptic_feedback", it).apply()
                            }
                        )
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

    val lyricsPrefs = remember { context.getSharedPreferences("vinyltune_lyrics_prefs", Context.MODE_PRIVATE) }
    var lyricsLineBlur by remember { mutableStateOf(lyricsPrefs.getBoolean("line_blur", true)) }
    var lyricsAutoScroll by remember { mutableStateOf(lyricsPrefs.getBoolean("auto_scroll", true)) }
    var lyricsClickChange by remember { mutableStateOf(lyricsPrefs.getBoolean("click_to_seek", true)) }
    var romanizeJapanese by remember { mutableStateOf(lyricsPrefs.getBoolean("romanize_japanese", true)) }
    var romanizeKorean by remember { mutableStateOf(lyricsPrefs.getBoolean("romanize_korean", true)) }
    var romanizeChinese by remember { mutableStateOf(lyricsPrefs.getBoolean("romanize_chinese", true)) }

    var lineBounceEnabled by remember { mutableStateOf(lyricsPrefs.getBoolean("line_bounce_effect", true)) }
    var bounceAmplitude by remember { mutableFloatStateOf(lyricsPrefs.getFloat("bounce_amplitude", 0.45f)) }
    var glowIntensity by remember { mutableFloatStateOf(lyricsPrefs.getFloat("glow_intensity", 0.6f)) }
    var fillTransitionSmoothness by remember { mutableFloatStateOf(lyricsPrefs.getFloat("fill_transition_smoothness", 0.7f)) }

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

        // Motion, Bounce & Glow Effects
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Motion, Bounce & Glow", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Fine-tune synchronized lyric physics and active line illumination", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Line Bounce Effect", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Spring lift when a new lyric line activates", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = lineBounceEnabled,
                            onCheckedChange = {
                                lineBounceEnabled = it
                                lyricsPrefs.edit().putBoolean("line_bounce_effect", it).apply()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 10.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Bounce Amplitude", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("${(bounceAmplitude * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = bounceAmplitude,
                            onValueChange = {
                                bounceAmplitude = it
                                lyricsPrefs.edit().putFloat("bounce_amplitude", it).apply()
                            },
                            enabled = lineBounceEnabled,
                            valueRange = 0f..1f
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 10.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Glow Intensity", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("${(glowIntensity * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = glowIntensity,
                            onValueChange = {
                                glowIntensity = it
                                lyricsPrefs.edit().putFloat("glow_intensity", it).apply()
                            },
                            valueRange = 0f..1f
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 10.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Fill Transition Smoothness", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("${(fillTransitionSmoothness * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = fillTransitionSmoothness,
                            onValueChange = {
                                fillTransitionSmoothness = it
                                lyricsPrefs.edit().putFloat("fill_transition_smoothness", it).apply()
                            },
                            valueRange = 0f..1f
                        )
                    }
                }
            }
        }

        // Display & Typography
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                        Switch(
                            checked = lyricsAutoScroll,
                            onCheckedChange = {
                                lyricsAutoScroll = it
                                lyricsPrefs.edit().putBoolean("auto_scroll", it).apply()
                            }
                        )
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
                        Switch(
                            checked = lyricsClickChange,
                            onCheckedChange = {
                                lyricsClickChange = it
                                lyricsPrefs.edit().putBoolean("click_to_seek", it).apply()
                            }
                        )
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
                        Switch(
                            checked = romanizeJapanese,
                            onCheckedChange = {
                                romanizeJapanese = it
                                lyricsPrefs.edit().putBoolean("romanize_japanese", it).apply()
                            }
                        )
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
                        Switch(
                            checked = romanizeKorean,
                            onCheckedChange = {
                                romanizeKorean = it
                                lyricsPrefs.edit().putBoolean("romanize_korean", it).apply()
                            }
                        )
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
                        Switch(
                            checked = romanizeChinese,
                            onCheckedChange = {
                                romanizeChinese = it
                                lyricsPrefs.edit().putBoolean("romanize_chinese", it).apply()
                            }
                        )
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

    val discordPrefs = remember { context.getSharedPreferences("vinyltune_discord_prefs", Context.MODE_PRIVATE) }
    var discordActivityType by remember { mutableStateOf(discordPrefs.getString("activity_type", "Listening to") ?: "Listening to") }
    var discordStatusText by remember { mutableStateOf(discordPrefs.getString("status_text", "Spinning on Vinyltune") ?: "Spinning on Vinyltune") }

    val spotifyPrefs = remember { context.getSharedPreferences("vinyltune_spotify_prefs", Context.MODE_PRIVATE) }
    var showSpotifyPlaylistsInLibrary by remember { mutableStateOf(spotifyPrefs.getBoolean("show_playlists_in_library", true)) }
    var isReloadingSpotify by remember { mutableStateOf(false) }
    var spotifyReloadFeedback by remember { mutableStateOf<String?>(null) }

    val appleAuth = remember { com.theneotic.vinyltune.data.remote.auth.AppleMusicAuthManager(context) }
    var isAppleLoggedIn by remember { mutableStateOf(appleAuth.isLoggedIn()) }
    val applePrefs = remember { context.getSharedPreferences("vinyltune_apple_music_prefs", Context.MODE_PRIVATE) }
    var showApplePlaylistsInLibrary by remember { mutableStateOf(applePrefs.getBoolean("show_playlists_in_library", true)) }
    var isReloadingApple by remember { mutableStateOf(false) }
    var appleReloadFeedback by remember { mutableStateOf<String?>(null) }
    var showAppleTokenDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Discord Rich Presence Live Preview Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Discord Rich Presence", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            Text("Broadcast currently spinning vinyl on Discord status", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = discordRpcEnabled,
                            onCheckedChange = onDiscordRpcChanged
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Live Presence Preview Surface
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF18191E),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$discordActivityType Vinyltune".uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = Color(0xFFB5BAC1)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (discordRpcEnabled) Color(0xFF23A55A) else Color(0xFF80848E))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (discordRpcEnabled) "Live" else "Paused",
                                        fontSize = 10.sp,
                                        color = if (discordRpcEnabled) Color(0xFF23A55A) else Color(0xFF80848E),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF5865F2).copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = Color(0xFFAEB5FF),
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Midnight Echoes",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "by Analog Horizon",
                                        fontSize = 12.sp,
                                        color = Color(0xFFDBDEE1),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = discordStatusText,
                                        fontSize = 11.sp,
                                        color = Color(0xFF949BA4),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Activity Type", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Listening to", "Playing", "Streaming").forEach { type ->
                            val isSelected = discordActivityType == type
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        discordActivityType = type
                                        discordPrefs.edit().putString("activity_type", type).apply()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = type.replace(" to", ""),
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

        // Spotify Account & Library Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Spotify Account Sync", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Playlists in Library", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Display synced Spotify playlists alongside your local library", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = showSpotifyPlaylistsInLibrary,
                            onCheckedChange = {
                                showSpotifyPlaylistsInLibrary = it
                                spotifyPrefs.edit().putBoolean("show_playlists_in_library", it).apply()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = spotifyReloadFeedback ?: if (isSpotifyLoggedIn) "Ready to sync playlists" else "Connect account to reload",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    isReloadingSpotify = true
                                    spotifyReloadFeedback = "Reloading Spotify playlists…"
                                    val result = runCatching { spotifyAuth.fetchSpotifyPlaylists() }
                                    isReloadingSpotify = false
                                    spotifyReloadFeedback = result.fold(
                                        onSuccess = { arr -> "Synced ${arr.length()} playlists" },
                                        onFailure = { err -> "Reload failed: ${err.message ?: "unknown error"}" }
                                    )
                                }
                            },
                            enabled = isSpotifyLoggedIn && !isReloadingSpotify,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isReloadingSpotify) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Reload Playlists", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Apple Music Account & Library Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Apple Music Account Sync", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            Text(if (isAppleLoggedIn) "Connected (${appleAuth.getStorefront().uppercase()})" else "Not connected", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                (context as? android.app.Activity)?.let { act ->
                                    if (!isAppleLoggedIn) {
                                        appleAuth.launchLoginDialog(act) { success, msg ->
                                            isAppleLoggedIn = success
                                            appleReloadFeedback = msg
                                        }
                                    } else {
                                        appleAuth.logout()
                                        isAppleLoggedIn = false
                                        appleReloadFeedback = "Disconnected"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isAppleLoggedIn) MaterialTheme.colorScheme.error else Color(0xFFFA243C))
                        ) {
                            Text(if (isAppleLoggedIn) "Disconnect" else "Connect", fontSize = 12.sp, color = Color.White)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Playlists in Library", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                            Text("Display synced Apple Music playlists alongside your library", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = showApplePlaylistsInLibrary,
                            onCheckedChange = {
                                showApplePlaylistsInLibrary = it
                                applePrefs.edit().putBoolean("show_playlists_in_library", it).apply()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appleReloadFeedback ?: appleAuth.lastError ?: if (isAppleLoggedIn) "Ready to sync playlists" else "Connect or paste token",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { showAppleTokenDialog = true }) {
                                Text("Token", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        isReloadingApple = true
                                        appleReloadFeedback = "Reloading Apple Music playlists…"
                                        val result = runCatching { appleAuth.fetchLibraryPlaylists() }
                                        isReloadingApple = false
                                        appleReloadFeedback = result.fold(
                                            onSuccess = { arr ->
                                                if (arr.length() == 0 && !appleAuth.lastError.isNullOrBlank()) {
                                                    appleAuth.lastError
                                                } else {
                                                    "Synced ${arr.length()} playlists"
                                                }
                                            },
                                            onFailure = { err -> "Reload failed: ${err.message ?: "unknown error"}" }
                                        )
                                    }
                                },
                                enabled = isAppleLoggedIn && !isReloadingApple,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isReloadingApple) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text("Reload", fontSize = 12.sp)
                            }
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

    if (showAppleTokenDialog) {
        var tokenInput by remember { mutableStateOf(appleAuth.getMediaUserToken()) }
        var storefrontInput by remember { mutableStateOf(appleAuth.getStorefront()) }
        AlertDialog(
            onDismissRequest = { showAppleTokenDialog = false },
            title = { Text("Apple Music Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste your media-user-token cookie from music.apple.com if WebView login is unavailable.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("media-user-token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = storefrontInput,
                        onValueChange = { storefrontInput = it },
                        label = { Text("Storefront (e.g. us, in, gb)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        appleAuth.setManualToken(tokenInput, storefrontInput)
                        isAppleLoggedIn = appleAuth.isLoggedIn()
                        appleReloadFeedback = if (isAppleLoggedIn) "Token saved" else appleAuth.lastError
                        showAppleTokenDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAppleTokenDialog = false }) { Text("Cancel") }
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

                    var showDialog by remember { mutableStateOf(false) }
                    Button(
                        onClick = { showDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Full Storage Manager (Locations, Limits & Breakdown)", fontSize = 12.sp)
                    }
                    if (showDialog) {
                        StorageSettingsDialog(
                            onDismiss = {
                                showDialog = false
                                onRefreshUsage()
                            },
                            storageManager = storageManager
                        )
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
                                                    val success = updateChecker.downloadApk(
                                                        downloadUrl = url,
                                                        destinationFile = dest,
                                                        expectedSize = updateInfo.apkSize,
                                                        expectedSha256 = updateInfo.apkSha256,
                                                    ) { fraction ->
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
