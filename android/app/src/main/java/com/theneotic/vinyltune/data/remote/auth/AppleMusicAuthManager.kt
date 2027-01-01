package com.theneotic.vinyltune.data.remote.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.theneotic.vinyltune.data.DebugLog as Log
import com.theneotic.vinyltune.data.Http
import com.theneotic.vinyltune.data.remote.canvas.AppleMusicCanvas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Handles Apple Music WebView authentication (`media-user-token` cookie capture),
 * manual token fallback, cached user playlists, and Apple Music API calls
 * (`amp-api.music.apple.com/v1`) for both private library playlists and public links.
 */
class AppleMusicAuthManager(private val context: Context) {

    companion object {
        private const val TAG = "AppleMusicAuth"
        private const val PREFS_NAME = "vinyltune_apple_music_auth"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_MEDIA_USER_TOKEN = "media_user_token"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_STOREFRONT = "storefront"
        private const val KEY_CACHED_PLAYLISTS = "cached_playlists"

        const val LOGIN_URL = "https://music.apple.com/login"
        private const val AMP_API = "https://amp-api.music.apple.com"
        private const val ORIGIN = "https://music.apple.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        /** Parses an Apple Music playlist URL into (storefront, playlistId). */
        fun extractPlaylistRef(url: String): Pair<String, String>? {
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return null
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
            val host = uri.host?.lowercase().orEmpty()
            if (host != "music.apple.com" && !host.endsWith(".music.apple.com")) return null
            val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            val plIdx = segments.indexOf("playlist")
            if (plIdx == -1 || plIdx + 1 >= segments.size) return null
            val storefront = if (plIdx > 0 && segments[0].length == 2) segments[0].lowercase() else AppleMusicCanvas.storefront
            val candidate = segments.last().substringBefore("?")
            val id = if (candidate.startsWith("pl.") || candidate.length >= 6) candidate else return null
            return storefront to id
        }

        /** Parses an Apple Music album URL into (storefront, albumId). */
        fun extractAlbumRef(url: String): Pair<String, String>? {
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return null
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
            val host = uri.host?.lowercase().orEmpty()
            if (host != "music.apple.com" && !host.endsWith(".music.apple.com")) return null
            val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            val idx = segments.indexOf("album")
            if (idx == -1 || idx + 1 >= segments.size) return null
            val storefront = if (idx > 0 && segments[0].length == 2) segments[0].lowercase() else AppleMusicCanvas.storefront
            val id = segments.last().substringBefore("?").takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                ?: return null
            return storefront to id
        }

        fun formatArtworkUrl(template: String?, size: Int = 600): String {
            if (template.isNullOrBlank()) return ""
            return template
                .replace("{w}", size.toString())
                .replace("{h}", size.toString())
                .replace("{f}", "jpg")
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient = Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val mainScope = CoroutineScope(Dispatchers.Main)

    @Volatile
    var lastError: String? = null
        private set

    fun clearLastError() {
        lastError = null
    }

    fun getMediaUserToken(): String = prefs.getString(KEY_MEDIA_USER_TOKEN, "").orEmpty().trim()

    fun getStorefront(): String =
        prefs.getString(KEY_STOREFRONT, "").orEmpty().ifBlank { AppleMusicCanvas.storefront }

    fun isLoggedIn(): Boolean =
        prefs.getBoolean(KEY_IS_LOGGED_IN, false) && getMediaUserToken().isNotBlank()

    fun getAccountInfo(): JSONObject = JSONObject().apply {
        put("isLoggedIn", isLoggedIn())
        put("accountName", prefs.getString(KEY_ACCOUNT_NAME, "Apple Music") ?: "Apple Music")
        put("storefront", getStorefront())
        put("lastError", lastError ?: "")
    }

    fun setManualToken(token: String, storefront: String = "") {
        val clean = token.trim().removeSurrounding("\"")
        if (clean.isBlank()) {
            lastError = "Token cannot be empty"
            return
        }
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_MEDIA_USER_TOKEN, clean)
            .apply {
                if (storefront.trim().length == 2) {
                    putString(KEY_STOREFRONT, storefront.trim().lowercase())
                }
            }
            .apply()
        clearLastError()
    }

    fun logout() {
        prefs.edit().clear().apply()
        clearLastError()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }

    fun getCachedPlaylists(): JSONArray {
        val raw = prefs.getString(KEY_CACHED_PLAYLISTS, "").orEmpty()
        if (raw.isBlank()) return JSONArray()
        return runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
    }

    /**
     * Launches an interactive WebView login dialog for `music.apple.com` and automatically
     * captures the `media-user-token` cookie as soon as the user finishes signing in.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun launchLoginDialog(activity: Activity, onResult: (success: Boolean, message: String) -> Unit) {
        val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#0A0A0C"))
        }

        val webView = WebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.userAgentString = USER_AGENT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
        }

        val progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                8,
                Gravity.TOP
            )
            max = 100
        }

        val closeBtn = TextView(activity).apply {
            text = "Close"
            setTextColor(Color.WHITE)
            setPadding(36, 18, 36, 18)
            setBackgroundColor(Color.parseColor("#CC18181B"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { setMargins(0, 64, 24, 0) }
            setOnClickListener {
                dialog.dismiss()
                if (!isLoggedIn()) onResult(false, "Login cancelled")
            }
        }

        var completed = false
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        fun checkCookies(url: String?) {
            if (completed) return
            val urlsToCheck = listOfNotNull(
                url,
                "https://music.apple.com",
                "https://amp-api.music.apple.com",
                "https://apple.com"
            ).distinct()
            for (u in urlsToCheck) {
                val cookies = cookieManager.getCookie(u).orEmpty()
                val token = extractCookieValue(cookies, "media-user-token")
                if (!token.isNullOrBlank() && token.length > 20) {
                    completed = true
                    prefs.edit()
                        .putBoolean(KEY_IS_LOGGED_IN, true)
                        .putString(KEY_MEDIA_USER_TOKEN, token)
                        .putString(KEY_ACCOUNT_NAME, "Apple Music")
                        .apply()
                    clearLastError()
                    Log.i(TAG, "Captured Apple Music media-user-token successfully")
                    mainScope.launch {
                        dialog.dismiss()
                        onResult(true, "Connected to Apple Music")
                    }
                    return
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress >= 100) android.view.View.GONE else android.view.View.VISIBLE
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                checkCookies(url)
            }
        }

        dialog.setOnDismissListener {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }

        root.addView(webView)
        root.addView(progressBar)
        root.addView(closeBtn)
        dialog.setContentView(root)
        dialog.show()
        webView.loadUrl(LOGIN_URL)
    }

    private fun extractCookieValue(cookieHeader: String, name: String): String? {
        return cookieHeader.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter("=")
            ?.trim()
            ?.removeSurrounding("\"")
            ?.takeIf { it.isNotBlank() }
    }

    // ── Authenticated API helpers ────────────────────────────────────────────

    private suspend fun ampGet(url: String, requireUserToken: Boolean): String? =
        withContext(Dispatchers.IO) {
            val bearer = AppleMusicCanvas.token()
            if (bearer.isNullOrBlank()) {
                lastError = "Could not obtain Apple Music web player token"
                return@withContext null
            }
            val userToken = getMediaUserToken()
            if (requireUserToken && userToken.isBlank()) {
                lastError = "Apple Music not connected. Sign in under Settings › Integrations."
                return@withContext null
            }

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $bearer")
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .header("User-Agent", USER_AGENT)
                .apply {
                    if (userToken.isNotBlank()) header("Music-User-Token", userToken)
                }
                .build()

            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    when {
                        resp.isSuccessful -> {
                            clearLastError()
                            body
                        }
                        resp.code == 401 || resp.code == 403 -> {
                            lastError = if (requireUserToken) {
                                "Apple Music session expired (HTTP ${resp.code}). Please reconnect."
                            } else {
                                "Apple Music access denied (HTTP ${resp.code})."
                            }
                            null
                        }
                        else -> {
                            lastError = "Apple Music API error (HTTP ${resp.code})"
                            null
                        }
                    }
                }
            }.onFailure { e ->
                lastError = e.message ?: "Network error contacting Apple Music"
                Log.e(TAG, "ampGet failed: $url", e)
            }.getOrNull()
        }

    // ── User library playlists & tracks ──────────────────────────────────────

    /** Fetches all playlists in the signed-in user's Apple Music library (paginated). */
    suspend fun fetchLibraryPlaylists(): JSONArray = withContext(Dispatchers.IO) {
        val result = JSONArray()
        if (!isLoggedIn()) {
            lastError = "Connect Apple Music first"
            return@withContext result
        }

        // Refresh storefront from user profile if available
        fetchUserStorefront()?.let { sf ->
            prefs.edit().putString(KEY_STOREFRONT, sf).apply()
        }

        var nextUrl: String? = "$AMP_API/v1/me/library/playlists?limit=100"
        var guard = 0
        while (!nextUrl.isNullOrBlank() && guard < 20) {
            guard++
            val body = ampGet(nextUrl, requireUserToken = true) ?: break
            val root = runCatching { JSONObject(body) }.getOrNull() ?: break
            val data = root.optJSONArray("data") ?: JSONArray()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val attrs = item.optJSONObject("attributes") ?: continue
                val name = attrs.optString("name", "Apple Music Playlist")
                val artworkUrl = formatArtworkUrl(attrs.optJSONObject("artwork")?.optString("url"))
                val desc = attrs.optJSONObject("description")?.optString("standard").orEmpty()
                result.put(
                    JSONObject().apply {
                        put("id", id)
                        put("name", name)
                        put("description", desc)
                        put("artworkUrl", artworkUrl)
                        put("isLibrary", true)
                    }
                )
            }
            val next = root.optString("next").takeIf { it.isNotBlank() }
            nextUrl = next?.let { if (it.startsWith("http")) it else "$AMP_API$it" }
        }

        if (result.length() > 0) {
            prefs.edit().putString(KEY_CACHED_PLAYLISTS, result.toString()).apply()
        }
        result
    }

    private suspend fun fetchUserStorefront(): String? {
        val body = ampGet("$AMP_API/v1/me/storefront", requireUserToken = true) ?: return null
        return runCatching {
            JSONObject(body).optJSONArray("data")?.optJSONObject(0)?.optString("id")?.lowercase()
                ?.takeIf { it.length == 2 }
        }.getOrNull()
    }

    /** Fetches all tracks inside a library playlist (`p.xxx`), following `next` pagination. */
    suspend fun fetchLibraryPlaylistTracks(playlistId: String): JSONArray =
        fetchPaginatedTracks("$AMP_API/v1/me/library/playlists/$playlistId/tracks?limit=100", requireUserToken = true)

    /** Fetches all songs in the signed-in user's Apple Music library. */
    suspend fun fetchLibrarySongs(maxPages: Int = 10): JSONArray =
        fetchPaginatedTracks("$AMP_API/v1/me/library/songs?limit=100", requireUserToken = true, maxPages = maxPages)

    // ── Public catalog playlists & albums (no login needed) ──────────────────

    suspend fun fetchPublicPlaylist(url: String): Pair<JSONObject, JSONArray>? =
        withContext(Dispatchers.IO) {
            val (storefront, id) = extractPlaylistRef(url) ?: run {
                lastError = "Invalid Apple Music playlist link"
                return@withContext null
            }
            val apiUrl = "$AMP_API/v1/catalog/$storefront/playlists/$id".toHttpUrl().newBuilder()
                .addQueryParameter("include", "tracks")
                .build().toString()
            val body = ampGet(apiUrl, requireUserToken = false) ?: return@withContext null
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val item = root.optJSONArray("data")?.optJSONObject(0) ?: return@withContext null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val info = JSONObject().apply {
                put("id", id)
                put("name", attrs.optString("name", "Apple Music Playlist"))
                put("description", attrs.optJSONObject("description")?.optString("standard").orEmpty())
                put("artworkUrl", formatArtworkUrl(attrs.optJSONObject("artwork")?.optString("url")))
                put("storefront", storefront)
            }
            val tracksNode = item.optJSONObject("relationships")?.optJSONObject("tracks")
            val collected = JSONArray()
            tracksNode?.optJSONArray("data")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseTrack(arr.optJSONObject(i))?.let { collected.put(it) }
                }
            }
            var nextUrl = tracksNode?.optString("next")?.takeIf { it.isNotBlank() }
                ?.let { if (it.startsWith("http")) it else "$AMP_API$it" }
            var guard = 0
            while (!nextUrl.isNullOrBlank() && guard < 30) {
                guard++
                val pageBody = ampGet(nextUrl, requireUserToken = false) ?: break
                val pageRoot = runCatching { JSONObject(pageBody) }.getOrNull() ?: break
                val data = pageRoot.optJSONArray("data") ?: break
                for (i in 0 until data.length()) {
                    parseTrack(data.optJSONObject(i))?.let { collected.put(it) }
                }
                val next = pageRoot.optString("next").takeIf { it.isNotBlank() }
                nextUrl = next?.let { if (it.startsWith("http")) it else "$AMP_API$it" }
            }
            info to collected
        }

    suspend fun fetchPublicAlbum(url: String): Pair<JSONObject, JSONArray>? =
        withContext(Dispatchers.IO) {
            val (storefront, id) = extractAlbumRef(url) ?: run {
                lastError = "Invalid Apple Music album link"
                return@withContext null
            }
            val apiUrl = "$AMP_API/v1/catalog/$storefront/albums/$id".toHttpUrl().newBuilder()
                .addQueryParameter("include", "tracks")
                .build().toString()
            val body = ampGet(apiUrl, requireUserToken = false) ?: return@withContext null
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val item = root.optJSONArray("data")?.optJSONObject(0) ?: return@withContext null
            val attrs = item.optJSONObject("attributes") ?: JSONObject()
            val artwork = formatArtworkUrl(attrs.optJSONObject("artwork")?.optString("url"))
            val info = JSONObject().apply {
                put("id", id)
                put("name", attrs.optString("name", "Apple Music Album"))
                put("description", attrs.optString("artistName").orEmpty())
                put("artworkUrl", artwork)
                put("storefront", storefront)
            }
            val tracks = JSONArray()
            val arr = item.optJSONObject("relationships")?.optJSONObject("tracks")?.optJSONArray("data")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    parseTrack(arr.optJSONObject(i), fallbackArtwork = artwork)?.let { tracks.put(it) }
                }
            }
            info to tracks
        }

    private suspend fun fetchPaginatedTracks(
        initialUrl: String,
        requireUserToken: Boolean,
        maxPages: Int = 30
    ): JSONArray = withContext(Dispatchers.IO) {
        val out = JSONArray()
        var nextUrl: String? = initialUrl
        var guard = 0
        while (!nextUrl.isNullOrBlank() && guard < maxPages) {
            guard++
            val body = ampGet(nextUrl, requireUserToken = requireUserToken) ?: break
            val root = runCatching { JSONObject(body) }.getOrNull() ?: break
            val data = root.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                parseTrack(data.optJSONObject(i))?.let { out.put(it) }
            }
            val next = root.optString("next").takeIf { it.isNotBlank() }
            nextUrl = next?.let { if (it.startsWith("http")) it else "$AMP_API$it" }
        }
        out
    }

    private fun parseTrack(obj: JSONObject?, fallbackArtwork: String = ""): JSONObject? {
        if (obj == null) return null
        val attrs = obj.optJSONObject("attributes") ?: return null
        val title = attrs.optString("name").trim()
        if (title.isBlank()) return null
        val artist = attrs.optString("artistName").trim()
        val album = attrs.optString("albumName").trim()
        val durationMs = attrs.optLong("durationInMillis", 0L)
        val artwork = formatArtworkUrl(attrs.optJSONObject("artwork")?.optString("url"))
            .ifBlank { fallbackArtwork }
        return JSONObject().apply {
            put("id", obj.optString("id"))
            put("title", title)
            put("artist", artist)
            put("album", album)
            put("durationMs", durationMs)
            put("artworkUrl", artwork)
            put("isrc", attrs.optString("isrc"))
        }
    }
}
