package com.theneotic.vinyltune.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.theneotic.vinyltune.data.remote.lyrics.LyricsEditorState
import com.theneotic.vinyltune.data.remote.lyrics.LyricsLine
import com.theneotic.vinyltune.ui.theme.LocalAppearance

/**
 * Built-in Lyrics Editor dialog (Metrolist parity): 50-step undo/redo, live
 * tap-to-timestamp against current playhead, ±500ms global shift, add/delete lines.
 */
@Composable
fun LyricsEditorDialog(
    initialLines: List<LyricsLine>,
    currentPositionMs: Long,
    onSave: (List<LyricsLine>) -> Unit,
    onDismiss: () -> Unit,
) {
    val appearance = LocalAppearance.current
    val state = remember(initialLines) { LyricsEditorState(initialLines) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(appearance.customCornerRadiusDp.coerceIn(12, 28).dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Lyrics Editor", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { state.undo() }, enabled = state.canUndo) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                        }
                        IconButton(onClick = { state.redo() }, enabled = state.canRedo) {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                        }
                        TextButton(onClick = { onSave(state.lines); onDismiss() }) {
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { state.shiftAll(-500L) }, modifier = Modifier.weight(1f)) {
                        Text("-0.5s", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { state.shiftAll(+500L) }, modifier = Modifier.weight(1f)) {
                        Text("+0.5s", fontSize = 12.sp)
                    }
                    Button(onClick = { state.addLine(currentPositionMs, "") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Line", fontSize = 12.sp)
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                ) {
                    itemsIndexed(state.lines) { index, line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AssistChip(
                                onClick = { state.stampTime(index, currentPositionMs) },
                                label = {
                                    val s = line.startTimeMs / 1000
                                    Text("%d:%02d".format(s / 60, s % 60), fontSize = 11.sp)
                                },
                                leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = "Stamp", modifier = Modifier.size(14.dp)) },
                            )
                            OutlinedTextField(
                                value = line.text,
                                onValueChange = { state.updateText(index, it) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { state.deleteLine(index) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
