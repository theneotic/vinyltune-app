package com.theneotic.vinyltune.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.theneotic.vinyltune.data.local.storage.StorageCacheClearProgress
import com.theneotic.vinyltune.data.local.storage.StorageCacheKind
import com.theneotic.vinyltune.data.local.storage.StorageCacheLimits
import com.theneotic.vinyltune.data.local.storage.StorageFolderUpdateResult
import com.theneotic.vinyltune.data.local.storage.StorageLocationKind
import com.theneotic.vinyltune.data.local.storage.StorageLocationOption
import com.theneotic.vinyltune.data.local.storage.StorageLocationRepository
import com.theneotic.vinyltune.data.local.storage.StorageMigrationProgress
import com.theneotic.vinyltune.data.local.storage.StorageUsage
import com.theneotic.vinyltune.data.local.storage.StorageVaultManager
import com.theneotic.vinyltune.ui.theme.BorderSubtle
import com.theneotic.vinyltune.ui.theme.PureBlack
import com.theneotic.vinyltune.ui.theme.TextSecondary
import com.theneotic.vinyltune.ui.theme.VinylGold
import kotlinx.coroutines.launch

private enum class StorageDialogCategory(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val clearKind: StorageCacheKind,
    val confirmTitle: String,
    val confirmMessage: String,
    val limitKind: StorageCacheKind? = null,
) {
    AUDIO_CACHE(
        title = "Audio Cache",
        description = "Preloaded streams for instant playback",
        icon = Icons.Rounded.MusicNote,
        accent = Color(0xFF4FC3F7),
        clearKind = StorageCacheKind.SONGS,
        confirmTitle = "Clear Audio Cache?",
        confirmMessage = "Removes cached playback streams. They will re-download as you play.",
        limitKind = StorageCacheKind.SONGS,
    ),
    IMAGE_CACHE(
        title = "Cover Art Cache",
        description = "Album covers, artist photos, and lyrics cache",
        icon = Icons.Rounded.Image,
        accent = Color(0xFF81C784),
        clearKind = StorageCacheKind.IMAGES,
        confirmTitle = "Clear Cover Art Cache?",
        confirmMessage = "Removes cached artwork thumbnails and lyrics cache files.",
        limitKind = StorageCacheKind.IMAGES,
    ),
    CANVAS_CACHE(
        title = "Canvas Cache",
        description = "Looping motion artwork clips",
        icon = Icons.Rounded.SlowMotionVideo,
        accent = Color(0xFFBA68C8),
        clearKind = StorageCacheKind.CANVAS,
        confirmTitle = "Clear Canvas Cache?",
        confirmMessage = "Evicts all cached looping video clips safely.",
    ),
    DOWNLOADS(
        title = "Offline Downloads",
        description = "Tracks saved for offline playback",
        icon = Icons.Rounded.DownloadDone,
        accent = Color(0xFFFFB74D),
        clearKind = StorageCacheKind.DOWNLOADS,
        confirmTitle = "Delete All Downloads?",
        confirmMessage = "Removes all offline downloaded audio files from this device.",
    ),
    OTHER(
        title = "Database & Other",
        description = "Library index, WAL logs, and temporary files",
        icon = Icons.Rounded.Storage,
        accent = Color(0xFF90A4AE),
        clearKind = StorageCacheKind.DATABASE,
        confirmTitle = "Optimize Database?",
        confirmMessage = "Checkpoints and vacuums the local database to reclaim unused space.",
    ),
}

private val AudioLimitPresetsMb = listOf(256, 512, 1024, 2048, 5120, StorageCacheLimits.UNLIMITED_MB)
private val ImageLimitPresetsMb = listOf(128, 256, 512, 1024, StorageCacheLimits.UNLIMITED_MB)

@Composable
fun StorageSettingsDialog(
    onDismiss: () -> Unit,
    storageManager: StorageVaultManager? = null,
) {
    val context = LocalContext.current
    val manager = remember(storageManager, context) { storageManager ?: StorageVaultManager(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureBlack),
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .border(1.dp, BorderSubtle, RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "STORAGE & CACHE",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = VinylGold,
                        )
                        Text(
                            text = "Usage breakdown, limits & location",
                            fontSize = 11.sp,
                            color = TextSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = TextSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                StorageSettingsContent(
                    storageManager = manager,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun StorageSettingsContent(
    storageManager: StorageVaultManager,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val repo = storageManager.locationRepository

    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var selection by remember { mutableStateOf(repo.currentSelection()) }
    var limits by remember { mutableStateOf(repo.currentLimits()) }
    var pendingClear by remember { mutableStateOf<StorageDialogCategory?>(null) }
    var activeLimitPicker by remember { mutableStateOf<StorageCacheKind?>(null) }
    var clearProgress by remember { mutableStateOf<StorageCacheClearProgress?>(null) }
    var migrationProgress by remember { mutableStateOf<StorageMigrationProgress?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val customFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = repo.setCustomTreeUri(uri)
                statusMessage = when (result) {
                    StorageFolderUpdateResult.Success -> "Custom storage folder updated"
                    StorageFolderUpdateResult.InvalidTree -> "Selected folder is not valid"
                    StorageFolderUpdateResult.UnsupportedProvider -> "Storage provider not supported"
                    StorageFolderUpdateResult.NotWritable -> "Selected folder is not writable"
                }
                selection = repo.currentSelection()
            }
        }
    }

    LaunchedEffect(repo) {
        usage = repo.measureUsage()
        selection = repo.currentSelection()
        limits = repo.currentLimits()
    }

    suspend fun refreshUsage() {
        usage = repo.measureUsage()
        selection = repo.currentSelection()
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "overview") {
            StorageOverviewCard(
                usage = usage,
                selectedOption = selection.selectedOption,
            )
        }

        if (statusMessage != null) {
            item(key = "status") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { statusMessage = null }) {
                            Text("OK", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item(key = "location") {
            StorageLocationPickerCard(
                options = selection.options.values,
                selectedOption = selection.selectedOption,
                onSelectOption = { option ->
                    if (option.id != selection.selectedOption.id) {
                        scope.launch {
                            val result = repo.setStorageLocationAndMoveCache(option.id) { progress ->
                                migrationProgress = progress
                            }
                            migrationProgress = null
                            statusMessage = when (result) {
                                StorageFolderUpdateResult.Success -> "Storage location updated"
                                StorageFolderUpdateResult.NotWritable -> "Target location is not writable"
                                StorageFolderUpdateResult.InvalidTree -> "Invalid storage folder"
                                StorageFolderUpdateResult.UnsupportedProvider -> "Location unavailable"
                            }
                            refreshUsage()
                        }
                    }
                },
                onPickCustomFolder = { customFolderLauncher.launch(null) },
            )
        }

        item(key = "breakdown_header") {
            Text(
                text = "STORAGE BREAKDOWN",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
        }

        StorageDialogCategory.entries.forEach { category ->
            item(key = category.name) {
                val categoryBytes = usage?.bytesFor(category)
                val limitMb = when (category.limitKind) {
                    StorageCacheKind.SONGS -> limits.maxSongCacheMb
                    StorageCacheKind.IMAGES -> limits.maxImageCacheMb
                    else -> null
                }
                StorageCategoryRowCard(
                    category = category,
                    sizeBytes = categoryBytes,
                    limitMb = limitMb,
                    onLimitClick = category.limitKind?.let { kind -> { activeLimitPicker = kind } },
                    onClearClick = { pendingClear = category },
                )
            }
        }

        item(key = "smart_trim") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141414),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoDelete,
                        contentDescription = null,
                        tint = VinylGold,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Auto-Trim",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = "Automatically evict oldest cached files when limits are reached",
                            fontSize = 11.sp,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = limits.smartTrimmerEnabled,
                        onCheckedChange = { enabled ->
                            val updated = limits.copy(smartTrimmerEnabled = enabled)
                            limits = updated
                            repo.updateCacheLimits(updated)
                            if (enabled) {
                                scope.launch {
                                    storageManager.enforceSmartTrim()
                                    refreshUsage()
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    pendingClear?.let { category ->
        AlertDialog(
            onDismissRequest = { pendingClear = null },
            title = { Text(category.confirmTitle) },
            text = { Text(category.confirmMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingClear = null
                        scope.launch {
                            storageManager.clearCategory(category.clearKind) { progress ->
                                clearProgress = progress
                            }
                            clearProgress = null
                            statusMessage = "${category.title} updated"
                            refreshUsage()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClear = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    activeLimitPicker?.let { kind ->
        val presets = if (kind == StorageCacheKind.SONGS) AudioLimitPresetsMb else ImageLimitPresetsMb
        val currentMb = if (kind == StorageCacheKind.SONGS) limits.maxSongCacheMb else limits.maxImageCacheMb
        val title = if (kind == StorageCacheKind.SONGS) "Audio Cache Limit" else "Cover Art Cache Limit"
        StorageLimitDialog(
            title = title,
            presetsMb = presets,
            selectedMb = currentMb,
            onSelect = { megabytes ->
                val updated = if (kind == StorageCacheKind.SONGS) {
                    limits.copy(maxSongCacheMb = megabytes)
                } else {
                    limits.copy(maxImageCacheMb = megabytes)
                }
                limits = updated
                repo.updateCacheLimits(updated)
                activeLimitPicker = null
                if (updated.smartTrimmerEnabled) {
                    scope.launch {
                        storageManager.enforceSmartTrim()
                        refreshUsage()
                    }
                }
            },
            onDismiss = { activeLimitPicker = null },
        )
    }

    clearProgress?.let { progress ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Clearing cache…") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${progress.percent}%", fontSize = 12.sp, color = TextSecondary)
                }
            },
            confirmButton = {},
        )
    }

    migrationProgress?.let { progress ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Moving storage (${progress.phase.name.lowercase()})…") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("${progress.percent}%", fontSize = 12.sp, color = TextSecondary)
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun StorageOverviewCard(
    usage: StorageUsage?,
    selectedOption: StorageLocationOption,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF1A1A1A),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "TOTAL APP FOOTPRINT",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (usage == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = VinylGold)
                            Text("Measuring…", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    } else {
                        Text(
                            text = StorageLocationRepository.formatBytes(usage.totalBytes),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
                if (selectedOption.totalBytes > 0L) {
                    Text(
                        text = "${StorageLocationRepository.formatBytes(selectedOption.availableBytes)} free",
                        fontSize = 11.sp,
                        color = VinylGold,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (usage != null) {
                SegmentedUsageBar(usage = usage)

                val total = usage.totalBytes
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StorageDialogCategory.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { category ->
                                val bytes = usage.bytesFor(category)
                                val pct = if (total > 0L) ((bytes * 100.0) / total).toInt() else 0
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(category.accent),
                                    )
                                    Column {
                                        Text(
                                            text = category.title,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${StorageLocationRepository.formatBytes(bytes)} · $pct%",
                                            fontSize = 10.sp,
                                            color = TextSecondary,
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
}

@Composable
private fun SegmentedUsageBar(usage: StorageUsage) {
    val total = usage.totalBytes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(Color(0xFF2B2B2B)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        StorageDialogCategory.entries.forEach { category ->
            val rawFraction = if (total > 0L) usage.bytesFor(category).toFloat() / total else 0f
            val fraction by animateFloatAsState(
                targetValue = rawFraction,
                animationSpec = tween(durationMillis = 350),
                label = "segment_${category.name}",
            )
            if (fraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(category.accent),
                )
            }
        }
    }
}

@Composable
private fun StorageLocationPickerCard(
    options: List<StorageLocationOption>,
    selectedOption: StorageLocationOption,
    onSelectOption: (StorageLocationOption) -> Unit,
    onPickCustomFolder: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141414),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SdStorage,
                    contentDescription = null,
                    tint = VinylGold,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Storage Location",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = storageOptionTitle(selectedOption),
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(onClick = onPickCustomFolder) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Browse", fontSize = 11.sp)
                }
            }

            if (options.isNotEmpty()) {
                HorizontalDivider(color = BorderSubtle)
                options.forEach { option ->
                    val isSelected = option.id == selectedOption.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelectOption(option) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = storageOptionTitle(option),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = Color.White,
                            )
                            if (option.totalBytes > 0L) {
                                Text(
                                    text = "${StorageLocationRepository.formatBytes(option.availableBytes)} free of ${StorageLocationRepository.formatBytes(option.totalBytes)}",
                                    fontSize = 10.sp,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageCategoryRowCard(
    category: StorageDialogCategory,
    sizeBytes: Long?,
    limitMb: Int?,
    onLimitClick: (() -> Unit)?,
    onClearClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141414),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(category.accent.copy(alpha = 0.16f)),
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = category.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = category.description,
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = sizeBytes?.let(StorageLocationRepository::formatBytes) ?: "—",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onLimitClick != null && limitMb != null) {
                    OutlinedButton(onClick = onLimitClick) {
                        Text(
                            text = "Limit: ${formatLimitMb(limitMb)}",
                            fontSize = 11.sp,
                        )
                    }
                }
                TextButton(onClick = onClearClick) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (category == StorageDialogCategory.OTHER) "Optimize" else "Clear",
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageLimitDialog(
    title: String,
    presetsMb: List<Int>,
    selectedMb: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presetsMb.forEach { preset ->
                    val isSelected = preset == selectedMb
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) VinylGold else Color(0xFF262626))
                            .clickable { onSelect(preset) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = formatLimitMb(preset),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) PureBlack else Color.White,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

private fun StorageUsage.bytesFor(category: StorageDialogCategory): Long =
    when (category) {
        StorageDialogCategory.AUDIO_CACHE -> songCacheBytes
        StorageDialogCategory.IMAGE_CACHE -> imageCacheBytes + lyricsCacheBytes
        StorageDialogCategory.CANVAS_CACHE -> canvasCacheBytes
        StorageDialogCategory.DOWNLOADS -> downloadsBytes
        StorageDialogCategory.OTHER -> databaseBytes + otherBytes
    }

private fun storageOptionTitle(option: StorageLocationOption): String =
    when (option.kind) {
        StorageLocationKind.INTERNAL -> "Internal Storage"
        StorageLocationKind.REMOVABLE -> option.volumeLabel?.let { "SD Card ($it)" } ?: "Removable Storage"
        StorageLocationKind.CUSTOM_TREE -> option.volumeLabel ?: "Custom Folder"
    }

private fun formatLimitMb(mb: Int): String =
    when {
        mb == StorageCacheLimits.UNLIMITED_MB -> "Unlimited"
        mb >= 1024 && mb % 1024 == 0 -> "${mb / 1024} GB"
        else -> "$mb MB"
    }
