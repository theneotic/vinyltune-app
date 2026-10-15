package com.theneotic.vinylogue.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.theneotic.vinylogue.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinylogue.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinylogue.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeLoginDialog(
    activeAccount: YouTubeAccountEntity?,
    syncManager: YouTubeSyncManager,
    onDismiss: () -> Unit,
    onAccountUpdated: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var isSyncing by remember { mutableStateOf(false) }
    var syncResultText by remember { mutableStateOf<String?>(null) }
    var manualCookieText by remember { mutableStateOf("") }
    var showCookieInput by remember { mutableStateOf(false) }

    val rotationTransition = rememberInfiniteTransition(label = "syncSpin")
    val spinAngle by rotationTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        dragHandle = { BottomSheetDefaults.DragHandle(color = BorderSubtle) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Title Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = VinylGold,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "ACCOUNT & CLOUD SYNC",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "YouTube Music & Google Account Library",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (activeAccount != null) {
                // Active Account Profile Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceCard),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(DarkSurfaceHighlight),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!activeAccount.avatarUrl.isNullOrBlank()) {
                                Image(
                                    painter = rememberAsyncImagePainter(
                                        ImageRequest.Builder(LocalContext.current)
                                            .data(activeAccount.avatarUrl)
                                            .crossfade(true)
                                            .build()
                                    ),
                                    contentDescription = "Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = activeAccount.name.take(1).uppercase(),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VinylGold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAccount.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!activeAccount.channelHandle.isNullOrBlank()) {
                                Text(
                                    text = activeAccount.channelHandle,
                                    fontSize = 13.sp,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = "Status: Connected & Active",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = EmeraldForest
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Sync Library Action Button
                Button(
                    onClick = {
                        isSyncing = true
                        syncResultText = null
                        coroutineScope.launch {
                            val res = syncManager.syncLibrary(
                                cookies = activeAccount.cookie ?: "",
                                visitorData = activeAccount.visitorData,
                                dataSyncId = activeAccount.dataSyncId
                            )
                            isSyncing = false
                            res.onSuccess { summary ->
                                syncResultText = "Synced ${summary.likedSongsSynced} liked songs & ${summary.playlistsSynced} playlists!"
                                onAccountUpdated()
                            }.onFailure { err ->
                                syncResultText = "Sync error: ${err.localizedMessage ?: "Failed"}"
                            }
                        }
                    },
                    enabled = !isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = VinylGold, contentColor = PureBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isSyncing) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp).rotate(spinAngle)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Syncing Library...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(imageVector = Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sync Library Now", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // Not Logged In State
                Text(
                    text = "Sign in to synchronize your YouTube Music playlists, liked songs, and listening history with Vinylogue's offline engine.",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        showCookieInput = !showCookieInput
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VinylGold, contentColor = PureBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connect YouTube Music Account", fontWeight = FontWeight.Bold)
                }

                AnimatedVisibility(visible = showCookieInput) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        OutlinedTextField(
                            value = manualCookieText,
                            onValueChange = { manualCookieText = it },
                            label = { Text("Cookie / Token String") },
                            placeholder = { Text("Paste SAPISID / InnerTube Cookie") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VinylGold,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                if (manualCookieText.isNotBlank()) {
                                    isSyncing = true
                                    coroutineScope.launch {
                                        val res = syncManager.syncLibrary(manualCookieText.trim())
                                        isSyncing = false
                                        res.onSuccess {
                                            syncResultText = "Successfully connected!"
                                            onAccountUpdated()
                                        }.onFailure {
                                            syncResultText = "Verification failed: ${it.message}"
                                        }
                                    }
                                }
                            },
                            enabled = manualCookieText.isNotBlank() && !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight, contentColor = TextPrimary),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Validate & Connect")
                        }
                    }
                }
            }

            // Sync Feedback Message
            syncResultText?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = msg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (msg.contains("error", ignoreCase = true) || msg.contains("failed", ignoreCase = true)) CrimsonVelvet else EmeraldForest
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
