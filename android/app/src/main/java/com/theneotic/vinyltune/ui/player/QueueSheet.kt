package com.theneotic.vinyltune.ui.player

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.service.VinyltunePlaybackService
import com.theneotic.vinyltune.ui.component.PlayingIndicator
import com.theneotic.vinyltune.ui.theme.BaseDesignLanguage
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    queue: List<SongEntity>,
    currentSong: SongEntity?,
    isPlaying: Boolean = true,
    isAutoMixEnabled: Boolean,
    onToggleAutoMix: () -> Unit,
    onSelectTrack: (SongEntity) -> Unit,
    onRemoveFromQueue: ((Int) -> Unit)? = null,
    onReorderQueue: ((from: Int, to: Int) -> Unit)? = null,
    onClearQueue: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val appearance = LocalAppearance.current
    val cardRadius = appearance.customCornerRadiusDp.dp
    val artRadius = appearance.artworkShape.radius.coerceAtMost(24.dp)
    val sheetBg = if (appearance.baseDesignLanguage == BaseDesignLanguage.FROSTED_GLASS) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    var isLocked by remember { mutableStateOf(false) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var activeItemMenuIndex by remember { mutableStateOf<Int?>(null) }
    var isLoadingInfiniteRadio by remember { mutableStateOf(false) }

    val service = VinyltunePlaybackService.instance
    var isShuffle by remember { mutableStateOf(service?.isShuffleEnabled() ?: false) }
    var repeatMode by remember { mutableIntStateOf(service?.getRepeatMode() ?: 0) }

    val totalDurationMs = remember(queue) { queue.sumOf { it.durationMs } }
    fun formatDuration(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%02d:%02d".format(min, sec)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 18.dp)
        ) {
            // 1. Current Song Header (ArchiveTune Parity)
            if (currentSong != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AsyncImage(
                        model = currentSong.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(artRadius))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = currentSong.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentSong.artistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavorite?.invoke()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (currentSong.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (currentSong.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // 2. Action Pill Bar: Lock, 3-dots, Clear Queue, Track Count & Duration
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(cardRadius),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = if (appearance.baseDesignLanguage == BaseDesignLanguage.FLAT_MINIMAL) 0.35f else 0.6f
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Lock toggle
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isLocked = !isLocked
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = if (isLocked) "Locked" else "Unlocked",
                                tint = if (isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Clear Queue
                        IconButton(
                            onClick = { showClearConfirmation = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear Queue",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = "${queue.size} songs  •  ${formatDuration(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Playback Controls Button Group: Shuffle, Repeat, Infinite Autoplay (∞)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Shuffle Button
                Button(
                    onClick = {
                        val next = !isShuffle
                        isShuffle = next
                        service?.setShuffleModeEnabled(next)
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isShuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isShuffle) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", modifier = Modifier.size(18.dp))
                }

                // Repeat Button
                Button(
                    onClick = {
                        val next = when (repeatMode) {
                            0 -> 2 // All
                            2 -> 1 // One
                            else -> 0 // Off
                        }
                        repeatMode = next
                        service?.setRepeatMode(next)
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (repeatMode != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (repeatMode != 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = when (repeatMode) {
                            1 -> Icons.Rounded.RepeatOne
                            2 -> Icons.Rounded.Repeat
                            else -> Icons.Rounded.Repeat
                        },
                        contentDescription = "Repeat",
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Infinite Autoplay (∞) Toggle — gated by Automix feature flag
                if (appearance.enableAutomix) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleAutoMix()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAutoMixEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isAutoMixEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        if (isLoadingInfiniteRadio) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.AllInclusive, contentDescription = "Infinite Autoplay", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // 4. "Continue Playing" section header
            if (isAutoMixEnabled) {
                Spacer(modifier = Modifier.height(14.dp))
                Column {
                    Text(
                        text = "Continue Playing",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Autoplaying similar music automatically",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(8.dp))

            // 5. Track Queue List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(queue, key = { index, song -> "q_${index}_${song.songId}" }) { index, song ->
                    val isCurrent = song.songId == currentSong?.songId

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTrack(song) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = if (isCurrent) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                 else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Thumbnail with Animated Equalizer Wave Overlay when active
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = song.coverUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.45f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PlayingIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.height(18.dp)
                                        )
                                    }
                                }
                            }

                            // Track Info
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artistName}  •  ${formatDuration(song.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Actions: Item 3-dots menu & Reorder handle
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { activeItemMenuIndex = index },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "Options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (!isLocked) {
                                    Icon(
                                        Icons.Rounded.DragHandle,
                                        contentDescription = "Drag to reorder",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Item Options Dropdown Menu
                    if (activeItemMenuIndex == index) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { activeItemMenuIndex = null }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Play Next") },
                                leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, contentDescription = null) },
                                onClick = {
                                    activeItemMenuIndex = null
                                    val currentIdx = currentSong?.let { cur -> queue.indexOfFirst { it.songId == cur.songId } } ?: -1
                                    val rawTarget = if (currentIdx >= 0) currentIdx + 1 else 0
                                    val targetIndex = (if (index < rawTarget) rawTarget - 1 else rawTarget)
                                        .coerceIn(0, (queue.size - 1).coerceAtLeast(0))
                                    if (index != targetIndex) {
                                        if (onReorderQueue != null) {
                                            onReorderQueue(index, targetIndex)
                                        } else {
                                            service?.exoPlayer
                                                ?.takeIf { index in 0 until it.mediaItemCount && targetIndex in 0 until it.mediaItemCount }
                                                ?.moveMediaItem(index, targetIndex)
                                        }
                                    }
                                    Toast.makeText(context, "Playing next in rotation", Toast.LENGTH_SHORT).show()
                                }
                            )
                            if (!isLocked && index > 0) {
                                DropdownMenuItem(
                                    text = { Text("Move Up") },
                                    leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null) },
                                    onClick = {
                                        activeItemMenuIndex = null
                                        val target = index - 1
                                        if (onReorderQueue != null) {
                                            onReorderQueue(index, target)
                                        } else {
                                            service?.exoPlayer
                                                ?.takeIf { index in 0 until it.mediaItemCount && target in 0 until it.mediaItemCount }
                                                ?.moveMediaItem(index, target)
                                        }
                                    }
                                )
                            }
                            if (!isLocked && index < queue.lastIndex) {
                                DropdownMenuItem(
                                    text = { Text("Move Down") },
                                    leadingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null) },
                                    onClick = {
                                        activeItemMenuIndex = null
                                        val target = index + 1
                                        if (onReorderQueue != null) {
                                            onReorderQueue(index, target)
                                        } else {
                                            service?.exoPlayer
                                                ?.takeIf { index in 0 until it.mediaItemCount && target in 0 until it.mediaItemCount }
                                                ?.moveMediaItem(index, target)
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Remove from Queue") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    activeItemMenuIndex = null
                                    if (onRemoveFromQueue != null) {
                                        onRemoveFromQueue(index)
                                    } else {
                                        service?.exoPlayer
                                            ?.takeIf { index in 0 until it.mediaItemCount }
                                            ?.removeMediaItem(index)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation dialog for clearing queue
    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Clear playback queue?") },
            text = { Text("This will remove all queued tracks from playback.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmation = false
                        onClearQueue?.invoke()
                        onDismiss()
                    }
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
