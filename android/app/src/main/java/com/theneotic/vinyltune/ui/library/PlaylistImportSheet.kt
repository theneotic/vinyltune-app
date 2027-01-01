package com.theneotic.vinyltune.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.theneotic.vinyltune.data.remote.online.ImportPhase
import com.theneotic.vinyltune.data.remote.online.ImportSourcePlatform
import com.theneotic.vinyltune.data.remote.online.ImportTrackEntry
import com.theneotic.vinyltune.data.remote.online.PlaylistImportEngine
import com.theneotic.vinyltune.data.remote.online.ScoredCandidate
import com.theneotic.vinyltune.data.remote.online.TrackMatchStatus

/**
 * Interactive staged playlist import sheet (URL or connected library playlist).
 * Matches Midnight Instrument styling with live progress, review screen,
 * top-5 candidate picker, retry, and cancel controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistImportSheet(
    engine: PlaylistImportEngine,
    onDismiss: () -> Unit,
    onSaved: (playlistId: String, count: Int) -> Unit = { _, _ -> }
) {
    val state by engine.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var candidatePickerIndex by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(
        onDismissRequest = {
            if (state.phase != ImportPhase.SAVING) onDismiss()
        },
        sheetState = sheetState,
        containerColor = Color(0xFF101216),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.summary?.title?.takeIf { it.isNotBlank() && it != "Loading…" }
                            ?: "Import Playlist",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (state.phase) {
                            ImportPhase.IDLE -> "Apple Music, Spotify & YouTube Music links"
                            ImportPhase.FETCHING_INFO -> "Reading playlist info…"
                            ImportPhase.FETCHING_TRACKS -> "Fetching tracklist…"
                            ImportPhase.RESOLVING -> "Matching ${state.resolvedCount + state.failedCount}/${state.entries.size} tracks"
                            ImportPhase.REVIEW -> "Review matches before saving"
                            ImportPhase.SAVING -> "Saving to your library…"
                            ImportPhase.DONE -> "Import complete"
                            ImportPhase.ERROR -> "Import error"
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFF94A3B8))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = state.phase,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "import_phase"
            ) { phase ->
                when (phase) {
                    ImportPhase.IDLE -> UrlInputPhase(
                        url = state.urlInput,
                        onUrlChange = engine::updateUrlInput,
                        onSubmit = { engine.startFromUrl(state.urlInput) }
                    )

                    ImportPhase.FETCHING_INFO,
                    ImportPhase.FETCHING_TRACKS,
                    ImportPhase.SAVING -> LoadingPhase(
                        message = when (phase) {
                            ImportPhase.FETCHING_INFO -> "Fetching playlist details…"
                            ImportPhase.FETCHING_TRACKS -> "Loading tracks from ${state.summary?.platform?.label ?: "source"}…"
                            else -> "Saving playlist to your library…"
                        },
                        artworkUrl = state.summary?.artworkUrl.orEmpty()
                    )

                    ImportPhase.RESOLVING -> ResolvingPhase(
                        total = state.entries.size,
                        resolved = state.resolvedCount,
                        failed = state.failedCount,
                        artworkUrl = state.summary?.artworkUrl.orEmpty(),
                        onCancel = engine::cancelResolution
                    )

                    ImportPhase.REVIEW -> ReviewPhase(
                        entries = state.entries,
                        error = state.error,
                        onToggleIncluded = engine::toggleTrackIncluded,
                        onPickCandidate = { idx -> candidatePickerIndex = idx },
                        onRetryTrack = engine::retryTrack,
                        onRetryAllFailed = engine::retryAllFailed,
                        onSave = { engine.saveToLibrary(onSaved) },
                        onReset = engine::reset
                    )

                    ImportPhase.DONE -> DonePhase(
                        title = state.summary?.title ?: "Playlist",
                        savedCount = state.savedCount,
                        onImportMore = engine::reset,
                        onDone = onDismiss
                    )

                    ImportPhase.ERROR -> ErrorPhase(
                        message = state.error ?: "Something went wrong.",
                        onRetry = engine::retry,
                        onReset = engine::reset
                    )
                }
            }
        }
    }

    // Candidate Picker Sub-Sheet
    candidatePickerIndex?.let { idx ->
        val entry = state.entries.getOrNull(idx)
        if (entry != null) {
            CandidatePickerDialog(
                entry = entry,
                onSelect = { cand ->
                    engine.selectCandidate(idx, cand)
                    candidatePickerIndex = null
                },
                onDismiss = { candidatePickerIndex = null }
            )
        } else {
            candidatePickerIndex = null
        }
    }
}

@Composable
private fun UrlInputPhase(
    url: String,
    onUrlChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val detected = remember(url) { PlaylistImportEngine.detectPlatform(url) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F2937))
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Link, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Paste any Apple Music, Spotify, or YouTube Music playlist URL to match and import tracks.",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            placeholder = { Text("https://music.apple.com/... or spotify.com/...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            supportingText = if (url.isNotBlank() && detected != ImportSourcePlatform.UNKNOWN) {
                { Text("Detected: ${detected.label}", color = Color(0xFF38BDF8), fontSize = 11.sp) }
            } else null
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onSubmit,
            enabled = url.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Fetch Playlist", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LoadingPhase(message: String, artworkUrl: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(18.dp))
        }
        CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(text = message, color = Color(0xFFCBD5E1), fontSize = 14.sp)
    }
}

@Composable
private fun ResolvingPhase(
    total: Int,
    resolved: Int,
    failed: Int,
    artworkUrl: String,
    onCancel: () -> Unit
) {
    val done = resolved + failed
    val progress = if (total > 0) done.toFloat() / total.toFloat() else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
        Text("Matching tracks to playable audio…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("$resolved matched", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (failed > 0) {
                Text("$failed unmatched", color = Color(0xFFFB7185), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Text("$done / $total", color = Color(0xFF94A3B8), fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(18.dp))
        OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp)) {
            Text("Stop & Review")
        }
    }
}

@Composable
private fun ReviewPhase(
    entries: List<ImportTrackEntry>,
    error: String?,
    onToggleIncluded: (Int) -> Unit,
    onPickCandidate: (Int) -> Unit,
    onRetryTrack: (Int) -> Unit,
    onRetryAllFailed: () -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit
) {
    val selectedCount = entries.count { it.included && it.selectedCandidate != null }
    val failedCount = entries.count { it.selectedCandidate == null }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!error.isNullOrBlank()) {
            Text(error, color = Color(0xFFFB7185), fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$selectedCount of ${entries.size} selected",
                fontSize = 12.sp,
                color = Color(0xFF94A3B8)
            )
            if (failedCount > 0) {
                TextButton(onClick = onRetryAllFailed) {
                    Text("Retry $failedCount unmatched", fontSize = 12.sp, color = Color(0xFF38BDF8))
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(entries, key = { idx, item -> "${idx}_${item.source.title}_${item.source.artist}" }) { idx, entry ->
                val matched = entry.selectedCandidate
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF181B22))
                        .clickable(enabled = matched != null) { onToggleIncluded(idx) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = entry.included && matched != null,
                        enabled = matched != null,
                        onCheckedChange = { onToggleIncluded(idx) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.source.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                entry.status == TrackMatchStatus.RESOLVING -> "Searching…"
                                matched != null -> "→ ${matched.song.title} • ${matched.song.artist} (${(matched.confidence * 100).toInt()}%)"
                                else -> "No match found • ${entry.source.artist}"
                            },
                            fontSize = 11.sp,
                            color = when {
                                matched != null -> Color(0xFF86EFAC)
                                else -> Color(0xFFFB7185)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (entry.candidates.isNotEmpty()) {
                        IconButton(onClick = { onPickCandidate(idx) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap match", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                        }
                    } else if (entry.status == TrackMatchStatus.FAILED) {
                        IconButton(onClick = { onRetryTrack(idx) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Back")
            }
            Button(
                onClick = onSave,
                enabled = selectedCount > 0,
                modifier = Modifier.weight(2f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save $selectedCount Tracks", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DonePhase(
    title: String,
    savedCount: Int,
    onImportMore: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text("Saved \"$title\"", fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("$savedCount tracks added to your library", fontSize = 13.sp, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(22.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onImportMore,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Import More")
            }
            Button(
                onClick = onDone,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun ErrorPhase(
    message: String,
    onRetry: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(message, color = Color(0xFFE2E8F0), fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Text("Back")
            }
            Button(
                onClick = onRetry,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Retry")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidatePickerDialog(
    entry: ImportTrackEntry,
    onSelect: (ScoredCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF14171D),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Choose match for \"${entry.source.title}\"", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.source.artist, fontSize = 12.sp, color = Color(0xFF94A3B8))
            Spacer(modifier = Modifier.height(12.dp))
            entry.candidates.forEachIndexed { i, cand ->
                val isSelected = entry.selectedCandidate?.song?.videoId == cand.song.videoId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) Color(0xFF38BDF8) else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(cand) },
                    color = Color(0xFF1E222B)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!cand.song.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = cand.song.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2D3340)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF94A3B8))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cand.song.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${cand.song.artist} • ${cand.song.durationText ?: "--:--"}", fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = "${(cand.confidence * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (cand.confidence >= 0.8) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                        )
                    }
                }
                if (i < entry.candidates.lastIndex) HorizontalDivider(color = Color.Transparent)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Close")
            }
        }
    }
}
