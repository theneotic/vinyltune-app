package com.theneotic.vinyltune.ui.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.remote.auth.YouTubeSyncManager
import com.theneotic.vinyltune.ui.theme.*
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
    var isWebViewOpen by remember { mutableStateOf(false) }
    var showManualTokenInput by remember { mutableStateOf(false) }
    var manualTokenText by remember { mutableStateOf("") }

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
        onDismissRequest = {
            if (isWebViewOpen) {
                isWebViewOpen = false
            } else {
                onDismiss()
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) }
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
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ACCOUNT & CLOUD SYNC",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "YouTube Music & Google Account Library",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isWebViewOpen) {
                    IconButton(onClick = { isWebViewOpen = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close WebView", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isWebViewOpen) {
                // In-App Google Authentication WebView
                Text(
                    text = "Sign in to your Google Account. Session cookies and playlist tokens will be captured automatically.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                ) {
                    GoogleLoginWebView(
                        onAuthSuccess = { cookies, visitorData, dataSyncId ->
                            isWebViewOpen = false
                            isSyncing = true
                            syncResultText = "Credentials intercepted! Syncing library..."
                            coroutineScope.launch {
                                val res = syncManager.syncLibrary(
                                    cookies = cookies,
                                    visitorData = visitorData,
                                    dataSyncId = dataSyncId
                                )
                                isSyncing = false
                                res.onSuccess { summary ->
                                    syncResultText = "Connected as ${summary.accountName}! Synced ${summary.likedSongsSynced} liked tracks & ${summary.playlistsSynced} playlists."
                                    onAccountUpdated()
                                }.onFailure { err ->
                                    syncResultText = "Sync error: ${err.localizedMessage ?: "Failed"}"
                                }
                            }
                        }
                    )
                }
            } else if (activeAccount != null) {
                // Active Account Profile Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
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
                                .background(MaterialTheme.colorScheme.surface),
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
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAccount.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeAccount.email.ifBlank { "Connected to YouTube Music" },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldForest)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Library Sync Active",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = EmeraldForest
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Sync Library Action Button
                Button(
                    onClick = {
                        isSyncing = true
                        syncResultText = "Syncing with cloud library..."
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
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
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

                Spacer(modifier = Modifier.height(10.dp))

                // Switch / Re-login Button
                OutlinedButton(
                    onClick = { isWebViewOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(Icons.Rounded.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Switch / Re-authenticate Account", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                // Not Logged In State
                Text(
                    text = "Sign in to synchronize your YouTube Music playlists, liked songs, and listening history directly with Vinyltune's offline engine.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Primary Action: In-App Google Sign-In WebView
                Button(
                    onClick = { isWebViewOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sign In with Google Account", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Secondary Action: Advanced Token / Cookie Input
                TextButton(
                    onClick = { showManualTokenInput = !showManualTokenInput }
                ) {
                    Text(
                        text = if (showManualTokenInput) "Hide advanced token login" else "Advanced: Login with token or cookie",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = showManualTokenInput) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = manualTokenText,
                            onValueChange = { manualTokenText = it },
                            label = { Text("Cookie / Token String") },
                            placeholder = { Text("Paste SAPISID / InnerTube Cookie") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                if (manualTokenText.isNotBlank()) {
                                    isSyncing = true
                                    coroutineScope.launch {
                                        val res = syncManager.syncLibrary(manualTokenText.trim())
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
                            enabled = manualTokenText.isNotBlank() && !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Validate & Connect Token")
                        }
                    }
                }
            }

            // Sync Feedback Message
            syncResultText?.let { msg ->
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = msg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (msg.contains("error", ignoreCase = true) || msg.contains("failed", ignoreCase = true)) CrimsonVelvet else EmeraldForest
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Embedded WebView for standard Google OAuth / YouTube login.
 * Captures auth cookies and metadata via JavaScript evaluation on page load.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleLoginWebView(
    onAuthSuccess: (cookies: String, visitorData: String?, dataSyncId: String?) -> Unit
) {
    val visitorDataRef = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val dataSyncIdRef = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val completedRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("Android")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                webViewRef = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onRetrieveVisitorData(vd: String) {
                        visitorDataRef.set(vd)
                    }
                    @JavascriptInterface
                    fun onRetrieveDataSyncId(dsId: String) {
                        dataSyncIdRef.set(dsId)
                    }
                }, "Android")

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        val currentUrl = url ?: return
                        val cookieString = CookieManager.getInstance().getCookie(currentUrl) ?: ""

                        // Extract context tokens using injection script
                        view?.evaluateJavascript(
                            "(function(){try{var c=window.ytcfg;var y=window.yt&&window.yt.config_;var s=document.querySelectorAll('script');var v=(c&&c.get&&c.get('VISITOR_DATA'))||(y&&y.VISITOR_DATA);var d=(c&&c.get&&c.get('DATASYNC_ID'))||(y&&y.DATASYNC_ID);for(var i=0;i<s.length&&(!v||!d);i++){var x=s[i].textContent;if(!v){var vm=x.match(/[\"']VISITOR_DATA[\"']\\s*:\\s*[\"']([^\"']+)[\"']/);if(vm)v=vm[1];}if(!d){var dm=x.match(/[\"'](?:DATASYNC_ID|dataSyncId)[\"']\\s*:\\s*[\"']([^\"']+)[\"']/);if(dm)d=dm[1];}}if(v)Android.onRetrieveVisitorData(v);if(d)Android.onRetrieveDataSyncId(d);}catch(e){}})();",
                            null
                        )

                        // Check for complete YouTube authentication cookies
                        val hasSapisid = cookieString.contains("SAPISID") || cookieString.contains("__Secure-3PAPISID")
                        val hasSsid = cookieString.contains("SSID") || cookieString.contains("HSID") || cookieString.contains("SID")

                        val ytHost = runCatching { android.net.Uri.parse(currentUrl).host?.lowercase() }.getOrNull()
                        val isYtHost = ytHost == "youtube.com" || ytHost?.endsWith(".youtube.com") == true
                        if (hasSapisid && hasSsid && isYtHost && completedRef.compareAndSet(false, true)) {
                            onAuthSuccess(cookieString, visitorDataRef.get(), dataSyncIdRef.get())
                        }
                    }
                }

                loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com")
            }
        }
    )
}
