package com.theneotic.vinyltune.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.theneotic.vinyltune.data.remote.updates.UpdateChecker
import com.theneotic.vinyltune.data.remote.updates.UpdateDownloadState
import java.util.Locale

private val DIALOG_CORNER_RADIUS = 24.dp
private val NOTES_MAX_HEIGHT = 220.dp

/**
 * Clean Material 3 dialog presenting an available Vinyltune update, its release
 * notes, live APK download progress, verification/error states, and install action.
 */
@Composable
fun UpdateAvailableDialog(
    version: String,
    notes: String?,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: () -> Unit,
    modifier: Modifier = Modifier,
    hasApkAsset: Boolean = true,
    isPrerelease: Boolean = false,
    downloadState: UpdateDownloadState? = null,
) {
    val observedState by UpdateChecker.download.collectAsStateWithLifecycle()
    val state = downloadState ?: observedState

    val formattedNotes = remember(notes) {
        if (notes.isNullOrBlank()) null else formatReleaseNotes(notes)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = state !is UpdateDownloadState.Verifying,
        ),
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(DIALOG_CORNER_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val iconContainerColor = when (state) {
                        is UpdateDownloadState.Ready -> MaterialTheme.colorScheme.primaryContainer
                        is UpdateDownloadState.Failed -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val iconTint = when (state) {
                        is UpdateDownloadState.Failed -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    val icon = when (state) {
                        is UpdateDownloadState.Ready -> Icons.Rounded.CheckCircle
                        is UpdateDownloadState.Failed -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.SystemUpdate
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(iconContainerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (state) {
                                is UpdateDownloadState.Ready -> "Update Ready"
                                is UpdateDownloadState.Downloading -> "Downloading Update"
                                is UpdateDownloadState.Verifying -> "Verifying Update"
                                is UpdateDownloadState.Failed -> "Update Failed"
                                UpdateDownloadState.Idle -> "Update Available"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VersionBadge(text = "v${version.removePrefix("v")}")
                            if (isPrerelease) {
                                VersionBadge(
                                    text = "Pre-release",
                                    isAccent = true,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Status message
                Text(
                    text = when (state) {
                        is UpdateDownloadState.Downloading ->
                            "Downloading Vinyltune v${version.removePrefix("v")}..."
                        is UpdateDownloadState.Verifying ->
                            "Checking APK integrity before installing..."
                        is UpdateDownloadState.Ready ->
                            "Vinyltune v${version.removePrefix("v")} is downloaded and verified. Ready to install."
                        is UpdateDownloadState.Failed ->
                            "Could not download Vinyltune v${version.removePrefix("v")}."
                        UpdateDownloadState.Idle ->
                            if (hasApkAsset) {
                                "A new version of Vinyltune is available to download and install."
                            } else {
                                "A new version of Vinyltune is available on GitHub Releases."
                            }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Download progress bar
                when (state) {
                    is UpdateDownloadState.Downloading -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        if (state.totalBytes != null && state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { state.fraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                strokeCap = StrokeCap.Round,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                strokeCap = StrokeCap.Round,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (state.totalBytes != null && state.totalBytes > 0L) {
                                    "${(state.fraction * 100).toInt()}%"
                                } else {
                                    "Downloading…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = if (state.totalBytes != null && state.totalBytes > 0L) {
                                    "${formatBytes(state.bytesDownloaded)} / ${formatBytes(state.totalBytes)}"
                                } else {
                                    formatBytes(state.bytesDownloaded)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is UpdateDownloadState.Verifying -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            strokeCap = StrokeCap.Round,
                        )
                    }

                    is UpdateDownloadState.Failed -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                textAlign = TextAlign.Start,
                            )
                        }
                    }

                    else -> Unit
                }

                // Release notes
                if (formattedNotes != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "What's New",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = NOTES_MAX_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = formattedNotes,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (state) {
                        is UpdateDownloadState.Downloading -> {
                            TextButton(onClick = onDismiss) {
                                Text("Hide")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onCancelDownload,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text("Cancel")
                            }
                        }

                        is UpdateDownloadState.Verifying -> {
                            Button(onClick = {}, enabled = false) {
                                Text("Verifying…")
                            }
                        }

                        is UpdateDownloadState.Ready -> {
                            TextButton(onClick = onDismiss) {
                                Text("Later")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = onInstall) {
                                Text("Install Now")
                            }
                        }

                        is UpdateDownloadState.Failed -> {
                            TextButton(onClick = onOpenReleasePage) {
                                Text("Release Page")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = onDownload) {
                                Text("Retry")
                            }
                        }

                        UpdateDownloadState.Idle -> {
                            TextButton(onClick = onDismiss) {
                                Text("Remind Me Later")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (hasApkAsset) {
                                Button(onClick = onDownload) {
                                    Text("Download Now")
                                }
                            } else {
                                Button(onClick = onOpenReleasePage) {
                                    Text("Open Release")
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
private fun VersionBadge(
    text: String,
    isAccent: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isAccent) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isAccent) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.ROOT, "%.1f MB", mb)
    } else {
        val kb = bytes / 1024.0
        String.format(Locale.ROOT, "%.0f KB", kb)
    }
}

/**
 * Converts common GitHub Release Markdown (headings, bullet lists, and `**bold**`)
 * into a clean [AnnotatedString] without requiring a third-party markdown dependency.
 */
private fun formatReleaseNotes(raw: String): AnnotatedString = buildAnnotatedString {
    val lines = raw.lines()
    lines.forEachIndexed { index, rawLine ->
        val trimmed = rawLine.trim()
        when {
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                val start = length
                appendInlineBold(heading)
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                append("• ")
                appendInlineBold(trimmed.substring(2))
            }
            else -> {
                appendInlineBold(rawLine.trimEnd())
            }
        }
        if (index < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.appendInlineBold(text: String) {
    var cursor = 0
    while (cursor < text.length) {
        val open = text.indexOf("**", startIndex = cursor)
        if (open == -1) {
            append(text.substring(cursor))
            break
        }
        val close = text.indexOf("**", startIndex = open + 2)
        if (close == -1) {
            append(text.substring(cursor))
            break
        }
        append(text.substring(cursor, open))
        val boldStart = length
        append(text.substring(open + 2, close))
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), boldStart, length)
        cursor = close + 2
    }
}
