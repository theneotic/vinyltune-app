package com.theneotic.vinyltune.ui.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.core.logcat.LogEntry
import com.theneotic.vinyltune.core.logcat.LogcatRepository
import com.theneotic.vinyltune.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun LogcatDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { LogcatRepository(context) }
    val logs by repo.observeEntries().collectAsState(initial = emptyList())
    var filterText by remember { mutableStateOf("") }

    val filteredLogs = remember(logs, filterText) {
        if (filterText.isBlank()) logs
        else logs.filter { it.message.contains(filterText, ignoreCase = true) || (it.tag?.contains(filterText, ignoreCase = true) == true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = PureBlack),
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "VINYLTUNE CONSOLE",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = VinylGold
                        )
                        Text(
                            text = "${filteredLogs.size} events captured",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Clear Logs
                        IconButton(onClick = { GlobalLog.clear() }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Clear", tint = TextSecondary)
                        }

                        // Export Logs Intent
                        IconButton(onClick = {
                            scope.launch {
                                val fullDump = buildString {
                                    append("=== VINYLTUNE ENGINE DEBUG DUMP ===\n")
                                    append("Captured At: ${java.util.Date()}\n\n")
                                    filteredLogs.forEach { entry ->
                                        append(GlobalLog.format(entry)).append("\n")
                                    }
                                }
                                val uri = repo.exportLogs(fullDump)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export Vinyltune Logs"))
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Export", tint = VinylGold)
                        }

                        // Close
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Search Filter Bar
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("Filter logs by tag or message...", color = TextSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = VinylGold,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Log list
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF070709), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredLogs) { entry ->
                        val color = when (entry.level) {
                            android.util.Log.ERROR -> Color(0xFFFF5252)
                            android.util.Log.WARN -> Color(0xFFFFB74D)
                            android.util.Log.INFO -> VinylGold
                            else -> TextSecondary
                        }
                        Text(
                            text = GlobalLog.format(entry),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = color,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }
    }
}
