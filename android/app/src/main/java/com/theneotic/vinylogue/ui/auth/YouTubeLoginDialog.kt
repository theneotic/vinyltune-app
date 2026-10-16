package com.theneotic.vinylogue.ui.auth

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
                Column(modifier = Modifier.weight(1f)) {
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

                if (isWebViewOpen) {
                    IconButton(onClick = { isWebViewOpen = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close WebView", tint = TextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isWebViewOpen) {
                // In-App Google Authentication WebView
                Text(
                    text = "Sign in to your Google Account. Session cookies and playlist tokens will be captured automatically.",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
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

                Spacer(modifier = Modifier.height(10.dp))

                // Switch / Re-login Button
                OutlinedButton(
                    onClick = { isWebViewOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(BorderSubtle)),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(Icons.Rounded.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp), tint = TextSecondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Switch / Re-authenticate Account", color = TextSecondary)
                }
            } else {
                // Not Logged In State
                Text(
                    text = "Sign in to synchronize your YouTube Music playlists, liked songs, and listening history directly with Vinylogue's offline engine.",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Primary Action: In-App Google Sign-In WebView
                Button(
                    onClick = { isWebViewOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = VinylGold, contentColor = PureBlack),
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
                        color = TextTertiary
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
                                focusedBorderColor = VinylGold,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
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
                            colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceHighlight, contentColor = TextPrimary),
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
    var capturedVisitorData: String? = null
    var capturedDataSyncId: String? = null

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onRetrieveVisitorData(vd: String) {
                        capturedVisitorData = vd
                    }
                    @JavascriptInterface
                    fun onRetrieveDataSyncId(dsId: String) {
                        capturedDataSyncId = dsId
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

                        if (hasSapisid && hasSsid && currentUrl.contains("youtube.com")) {
                            onAuthSuccess(cookieString, capturedVisitorData, capturedDataSyncId)
                        }
                    }
                }

                loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com")
            }
        }
    )
}
