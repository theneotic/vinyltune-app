package com.theneotic.vinyltune.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.theneotic.vinyltune.data.model.Song
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.ui.theme.LocalAppearance
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SELECTED_LINES = 6
private const val DEFAULT_SELECTED_LINES = 4
private const val SHARED_LYRICS_DIR = "shared_lyrics"
private const val SHARED_LYRICS_FILE = "lyrics_card.png"

/**
 * Material 3 modal dialog for picking 1–6 lyric lines, previewing the rendered
 * share card live via [renderLyricsShareCard], toggling Story (9:16) vs Compact
 * Strip and VinylTune logo visibility, and sharing the PNG via [FileProvider].
 */
@Composable
fun LyricsShareModal(
    lyrics: List<LyricsLine>,
    activeIndex: Int,
    songTitle: String,
    artistName: String,
    coverUrl: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = LocalAppearance.current

    val selectableIndices = remember(lyrics) {
        lyrics.indices.filter { lyrics[it].text.isNotBlank() }
    }

    val initialSelection = remember(selectableIndices, activeIndex) {
        if (selectableIndices.isEmpty()) {
            emptySet()
        } else {
            val anchorPos = selectableIndices.indexOfFirst { it >= activeIndex }
                .takeIf { it >= 0 } ?: (selectableIndices.size - 1)
            val count = minOf(DEFAULT_SELECTED_LINES, selectableIndices.size)
            val start = (anchorPos - 1).coerceIn(0, (selectableIndices.size - count).coerceAtLeast(0))
            selectableIndices.subList(start, start + count).toSet()
        }
    }

    var selectedIndices by remember(initialSelection) { mutableStateOf(initialSelection) }
    var isStoryMode by remember { mutableStateOf(false) }
    var showLogo by remember(appearance.lyricsCardShowLogo) {
        mutableStateOf(appearance.lyricsCardShowLogo)
    }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }
    var renderError by remember { mutableStateOf(false) }

    val showSub = appearance.enableAiTranslation ||
        appearance.lyricsAutoTranslate ||
        appearance.lyricsAutoRomanize

    val shareRequest = remember(selectedIndices, lyrics, songTitle, artistName, coverUrl, showSub) {
        val chosen = selectedIndices.sorted()
        val shareLines = buildList {
            chosen.forEachIndexed { pos, idx ->
                if (pos > 0 && idx > chosen[pos - 1] + 1) {
                    add(LyricsShareLine(text = "", subText = null, isGap = true))
                }
                val line = lyrics.getOrNull(idx) ?: return@forEachIndexed
                val sub = if (showSub) {
                    line.translation?.takeIf { it.isNotBlank() && it != line.text }
                        ?: line.romanization?.takeIf { it.isNotBlank() && it != line.text }
                } else {
                    null
                }
                add(LyricsShareLine(text = line.text, subText = sub))
            }
        }
        LyricsShareRequest(
            song = Song(
                videoId = "",
                title = songTitle,
                artist = artistName,
                thumbnailUrl = coverUrl,
            ),
            artworkUrl = coverUrl,
            lines = shareLines,
        )
    }

    LaunchedEffect(shareRequest, isStoryMode, showLogo) {
        if (shareRequest.lines.isEmpty()) {
            previewBitmap = null
            isRendering = false
            renderError = false
            return@LaunchedEffect
        }
        isRendering = true
        renderError = false
        val result = runCatching {
            renderLyricsShareCard(
                context = context,
                card = shareRequest,
                story = isStoryMode,
                showLogo = showLogo,
            )
        }
        result.onSuccess { bitmap ->
            previewBitmap = bitmap
        }.onFailure {
            previewBitmap = null
            renderError = true
        }
        isRendering = false
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectableIndices, initialSelection) {
        val firstSelected = initialSelection.minOrNull() ?: return@LaunchedEffect
        val listPos = selectableIndices.indexOf(firstSelected)
        if (listPos > 0) {
            listState.scrollToItem((listPos - 1).coerceAtLeast(0))
        }
    }

    val toggleLine: (Int) -> Unit = { idx ->
        selectedIndices = when {
            idx in selectedIndices -> selectedIndices - idx
            selectedIndices.size < MAX_SELECTED_LINES -> selectedIndices + idx
            else -> {
                Toast.makeText(
                    context,
                    "Select up to $MAX_SELECTED_LINES lines",
                    Toast.LENGTH_SHORT,
                ).show()
                selectedIndices
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(appearance.customCornerRadiusDp.coerceIn(12, 28).dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Share Lyrics",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${selectedIndices.size}/$MAX_SELECTED_LINES lines selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Live Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bitmap = previewBitmap
                    when {
                        bitmap != null -> {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Lyrics share card preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .alpha(if (isRendering) 0.55f else 1f),
                            )
                        }
                        selectedIndices.isEmpty() -> {
                            Text(
                                text = "Select 1–$MAX_SELECTED_LINES lines to preview card",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        renderError -> {
                            Text(
                                text = "Unable to render preview",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    if (isRendering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Format toggle: Story (9:16) vs Compact Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !isStoryMode,
                        onClick = { isStoryMode = false },
                        label = { Text("Compact Strip") },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = isStoryMode,
                        onClick = { isStoryMode = true },
                        label = { Text("Story (9:16)") },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Show VinylTune Logo toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLogo = !showLogo }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Show VinylTune Logo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Switch(
                        checked = showLogo,
                        onCheckedChange = { showLogo = it },
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "Pick 1–$MAX_SELECTED_LINES lines",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )

                // Lines picker
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(items = selectableIndices, key = { it }) { index ->
                        val line = lyrics[index]
                        val isSelected = index in selectedIndices
                        val atLimit = !isSelected && selectedIndices.size >= MAX_SELECTED_LINES

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (atLimit) 0.55f else 1f),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = if (isSelected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            onClick = { toggleLine(index) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { toggleLine(index) },
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = if (showSub) {
                                        line.translation?.takeIf { it.isNotBlank() && it != line.text }
                                            ?: line.romanization?.takeIf { it.isNotBlank() && it != line.text }
                                    } else {
                                        null
                                    }
                                    if (!sub.isNullOrBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Share action
                Button(
                    onClick = {
                        val bitmap = previewBitmap ?: return@Button
                        if (isSharing) return@Button
                        scope.launch {
                            isSharing = true
                            shareLyricsCardBitmap(context, bitmap)
                            isSharing = false
                        }
                    },
                    enabled = selectedIndices.isNotEmpty() && previewBitmap != null && !isSharing && !isRendering,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isSharing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSharing) "Preparing..." else "Share Card",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private suspend fun shareLyricsCardBitmap(context: Context, bitmap: Bitmap) {
    val uriResult = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, SHARED_LYRICS_DIR).apply { mkdirs() }
            val file = File(dir, SHARED_LYRICS_FILE)
            FileOutputStream(file).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "Could not encode PNG"
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    uriResult.onSuccess { uri ->
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Lyrics Card").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure { err ->
            Toast.makeText(
                context,
                "Could not open share sheet: ${err.localizedMessage ?: "error"}",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }.onFailure { err ->
        Toast.makeText(
            context,
            "Failed to share lyrics card: ${err.localizedMessage ?: "error"}",
            Toast.LENGTH_SHORT,
        ).show()
    }
}
