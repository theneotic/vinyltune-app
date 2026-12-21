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
import com.theneotic.vinyltune.core.logcat.GlobalLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor

/**
 * SpotifyAuthManager handles interactive Spotify connection, session cookie extraction,
 * token generation, user profile retrieval, and Spotify playlist library importing.
 */
class SpotifyAuthManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "vinyltune_spotify_auth"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_SP_DC = "sp_dc"
        private const val KEY_SP_KEY = "sp_key"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_ACCESS_TOKEN_EXPIRES = "access_token_expires"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_AVATAR = "account_avatar"
        private const val KEY_CACHED_PLAYLISTS = "cached_playlists"

        const val LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        private const val TOKEN_URL = "https://open.spotify.com/api/token"
        private const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.Main)

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getAccountInfo(): JSONObject {
        return JSONObject().apply {
            put("isLoggedIn", isLoggedIn())
            put("accountName", prefs.getString(KEY_ACCOUNT_NAME, "Spotify Listener") ?: "Spotify Listener")
            put("accountAvatar", prefs.getString(KEY_ACCOUNT_AVATAR, "") ?: "")
            put("hasToken", !prefs.getString(KEY_ACCESS_TOKEN, "").isNullOrBlank())
            val cachedPlaylistsRaw = prefs.getString(KEY_CACHED_PLAYLISTS, "[]") ?: "[]"
            put("playlists", JSONArray(cachedPlaylistsRaw))
        }
    }

    fun logout() {
        prefs.edit().clear().apply()
        try {
            val cookieManager = CookieManager.getInstance()
            val cookies = cookieManager.getCookie("https://open.spotify.com")
            if (cookies != null) {
                cookieManager.removeAllCookies(null)
                cookieManager.flush()
            }
        } catch (ignored: Exception) {}
        GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Spotify account session disconnected.")
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun launchLoginDialog(activity: Activity, onComplete: (Boolean, JSONObject) -> Unit) {
        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#121212"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Header bar
        val header = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#181818"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                140
            ).apply { gravity = Gravity.TOP }
            setPadding(32, 48, 32, 16)
        }

        val title = TextView(activity).apply {
            text = "Connect Spotify Account"
            setTextColor(Color.parseColor("#1DB954"))
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.START }
        }

        val closeBtn = TextView(activity).apply {
            text = "✕ Cancel"
            setTextColor(Color.parseColor("#B3B3B3"))
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
            setOnClickListener {
                dialog.dismiss()
                onComplete(false, getAccountInfo())
            }
        }

        header.addView(title)
        header.addView(closeBtn)

        val progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                10
            ).apply {
                gravity = Gravity.TOP
                topMargin = 140
            }
        }

        var captured = false

        val webView = WebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { topMargin = 150 }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                userAgentString = USER_AGENT
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
            }

            fun extractCookies(url: String?) {
                if (captured || url == null) return
                val cookieString = cookieManager.getCookie(url) ?: return

                var spDc: String? = null
                var spKey: String? = null

                val cookiePairs = cookieString.split(";")
                for (pair in cookiePairs) {
                    val parts = pair.trim().split("=", limit = 2)
                    if (parts.size == 2) {
                        if (parts[0] == "sp_dc") spDc = parts[1]
                        if (parts[0] == "sp_key") spKey = parts[1]
                    }
                }

                if (!spDc.isNullOrBlank()) {
                    captured = true
                    cookieManager.flush()
                    GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Captured sp_dc cookie! Authenticating Spotify token...")

                    prefs.edit()
                        .putBoolean(KEY_IS_LOGGED_IN, true)
                        .putString(KEY_SP_DC, spDc)
                        .putString(KEY_SP_KEY, spKey ?: "")
                        .apply()

                    scope.launch(Dispatchers.IO) {
                        try {
                            fetchSpotifyToken(spDc, spKey ?: "")
                            fetchSpotifyUserProfile()
                            fetchSpotifyPlaylists()
                        } catch (e: Exception) {
                            GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "Token fetch fallback: ${e.message}")
                        }

                        withContext(Dispatchers.Main) {
                            dialog.dismiss()
                            onComplete(true, getAccountInfo())
                        }
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    progressBar.visibility = android.view.View.VISIBLE
                    extractCookies(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    progressBar.visibility = android.view.View.GONE
                    extractCookies(url)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val targetUrl = request?.url?.toString()
                    extractCookies(targetUrl)
                    return false
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress >= 100) {
                        progressBar.visibility = android.view.View.GONE
                    } else {
                        progressBar.visibility = android.view.View.VISIBLE
                    }
                }
            }

            loadUrl(LOGIN_URL)
        }

        root.addView(webView)
        root.addView(header)
        root.addView(progressBar)

        dialog.setContentView(root)
        dialog.show()
    }

    suspend fun fetchSpotifyToken(spDc: String, spKey: String = ""): String {
        return withContext(Dispatchers.IO) {
            if (spDc.isNotBlank()) {
                runCatching {
                    com.theneotic.vinyltune.data.remote.canvas.SpotifyToken.init(context)
                    com.theneotic.vinyltune.data.settings.AppSettings.setSpotifySpdcToken(spDc)
                    com.theneotic.vinyltune.data.remote.canvas.SpotifyToken.invalidate()
                }
            }

            // Primary: TOTP-authenticated internal token endpoint (nuances.json + /api/server-time)
            val totpResult = runCatching {
                SpotifyPathfinder.fetchTotpAccessToken(spDc, spKey)
            }.getOrNull()
            if (totpResult != null && totpResult.accessToken.isNotBlank()) {
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, totpResult.accessToken)
                    .putLong(KEY_ACCESS_TOKEN_EXPIRES, totpResult.expiresAtMs)
                    .apply()
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Refreshed Spotify access token via TOTP.")
                return@withContext totpResult.accessToken
            }

            // Secondary: WebView-harvested token
            val harvestedToken = runCatching {
                com.theneotic.vinyltune.data.remote.canvas.SpotifyToken.accessToken()
            }.getOrNull().orEmpty()

            if (harvestedToken.isNotBlank()) {
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, harvestedToken)
                    .putLong(KEY_ACCESS_TOKEN_EXPIRES, System.currentTimeMillis() + 3_500_000L)
                    .apply()
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Refreshed Spotify access token via WebView harvest.")
                return@withContext harvestedToken
            }

            // Fallback: direct /api/token endpoint (if ever re-enabled upstream)
            val cookieHeader = if (spKey.isNotBlank()) "sp_dc=$spDc; sp_key=$spKey" else "sp_dc=$spDc"
            val tokenUrl = "$TOKEN_URL?reason=transport&productType=web-player"
            val req = Request.Builder()
                .url(tokenUrl)
                .header("User-Agent", USER_AGENT)
                .header("Cookie", cookieHeader)
                .build()

            val body = httpClient.newCall(req).execute().use { it.body?.string().orEmpty() }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()

            val accessToken = json.optString("accessToken", "")
            val expiresAt = json.optLong("accessTokenExpirationTimestampMs", 0L)

            if (accessToken.isNotBlank()) {
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, accessToken)
                    .putLong(KEY_ACCESS_TOKEN_EXPIRES, expiresAt)
                    .apply()
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Refreshed Spotify Web Player Access Token.")
            } else {
                GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "Unable to mint Spotify access token; verify sp_dc login.")
            }
            accessToken
        }
    }

    private suspend fun getValidToken(forceRefresh: Boolean = false): String {
        val cached = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty()
        val expiresAt = prefs.getLong(KEY_ACCESS_TOKEN_EXPIRES, 0L)
        if (!forceRefresh && cached.isNotBlank() && (expiresAt == 0L || System.currentTimeMillis() < expiresAt - 30_000L)) {
            return cached
        }
        val spDc = prefs.getString(KEY_SP_DC, "").orEmpty()
        val spKey = prefs.getString(KEY_SP_KEY, "").orEmpty()
        return if (spDc.isNotBlank()) fetchSpotifyToken(spDc, spKey) else cached
    }

    suspend fun fetchSpotifyUserProfile(): JSONObject {
        return withContext(Dispatchers.IO) {
            val token = getValidToken()
            if (token.isBlank()) return@withContext JSONObject()

            // Primary: GraphQL Pathfinder profile
            val gqlProfile = SpotifyPathfinder.fetchProfile(token)
            if (gqlProfile != null) {
                val displayName = gqlProfile.optString("display_name", "Spotify Listener")
                val avatarUrl = gqlProfile.optString("avatar_url", "")
                prefs.edit()
                    .putString(KEY_ACCOUNT_NAME, displayName)
                    .putString(KEY_ACCOUNT_AVATAR, avatarUrl)
                    .apply()
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Connected to Spotify account (GraphQL): $displayName")
                return@withContext gqlProfile
            }

            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me")
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer $token")
                .build()

            val body = httpClient.newCall(req).execute().use { it.body?.string().orEmpty() }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()

            val displayName = json.optString("display_name", "Spotify Listener")
            val images = json.optJSONArray("images")
            val avatarUrl = if (images != null && images.length() > 0) {
                images.getJSONObject(0).optString("url", "")
            } else ""

            prefs.edit()
                .putString(KEY_ACCOUNT_NAME, displayName)
                .putString(KEY_ACCOUNT_AVATAR, avatarUrl)
                .apply()

            GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Connected to Spotify account: $displayName")
            json
        }
    }

    suspend fun fetchSpotifyPlaylists(): JSONArray {
        return withContext(Dispatchers.IO) {
            var token = getValidToken()
            if (token.isBlank()) {
                GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "No Spotify token available to fetch playlists.")
                return@withContext JSONArray()
            }

            // Primary: GraphQL Pathfinder libraryV3 (supports web-player tokens reliably)
            val gqlPlaylists = SpotifyPathfinder.fetchPlaylists(token)
            if (gqlPlaylists != null && gqlPlaylists.length() > 0) {
                prefs.edit().putString(KEY_CACHED_PLAYLISTS, gqlPlaylists.toString()).apply()
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Loaded ${gqlPlaylists.length()} Spotify playlists via GraphQL.")
                return@withContext gqlPlaylists
            }

            fun doFetch(bearer: String): Pair<Int, String> {
                val req = Request.Builder()
                    .url("https://api.spotify.com/v1/me/playlists?limit=50")
                    .header("User-Agent", USER_AGENT)
                    .header("Authorization", "Bearer $bearer")
                    .build()
                return httpClient.newCall(req).execute().use { res ->
                    res.code to res.body?.string().orEmpty()
                }
            }

            var (code, body) = doFetch(token)
            if (code == 401) {
                token = getValidToken(forceRefresh = true)
                if (token.isNotBlank()) {
                    val retry = doFetch(token)
                    code = retry.first
                    body = retry.second
                }
            }
            if (code !in 200..299 || body.isBlank()) {
                GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "Spotify playlists HTTP $code")
                return@withContext JSONArray()
            }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()

            val items = json.optJSONArray("items") ?: JSONArray()
            val result = JSONArray()

            for (i in 0 until items.length()) {
                val p = items.optJSONObject(i) ?: continue
                val images = p.optJSONArray("images")
                val coverUrl = if (images != null && images.length() > 0) {
                    images.optJSONObject(0)?.optString("url", "").orEmpty()
                } else ""

                val playlistObj = JSONObject().apply {
                    put("id", p.optString("id"))
                    put("name", p.optString("name"))
                    put("description", p.optString("description"))
                    put("tracksCount", p.optJSONObject("tracks")?.optInt("total", 0) ?: 0)
                    put("coverUrl", coverUrl)
                    put("uri", p.optString("uri"))
                }
                result.put(playlistObj)
            }

            prefs.edit().putString(KEY_CACHED_PLAYLISTS, result.toString()).apply()
            GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Loaded ${result.length()} Spotify user playlists.")
            result
        }
    }

    suspend fun getPlaylistTracks(playlistId: String): JSONArray {
        return withContext(Dispatchers.IO) {
            if (playlistId.isBlank()) return@withContext JSONArray()
            var token = getValidToken()
            if (token.isBlank()) return@withContext JSONArray()

            // Primary: GraphQL Pathfinder fetchPlaylist
            val gqlTracks = SpotifyPathfinder.fetchPlaylistTracks(token, playlistId)
            if (gqlTracks != null && gqlTracks.length() > 0) {
                return@withContext gqlTracks
            }

            fun doFetch(bearer: String): Pair<Int, String> {
                val req = Request.Builder()
                    .url("https://api.spotify.com/v1/playlists/$playlistId/tracks?limit=100")
                    .header("User-Agent", USER_AGENT)
                    .header("Authorization", "Bearer $bearer")
                    .build()
                return httpClient.newCall(req).execute().use { res ->
                    res.code to res.body?.string().orEmpty()
                }
            }

            var (code, body) = doFetch(token)
            if (code == 401) {
                token = getValidToken(forceRefresh = true)
                if (token.isNotBlank()) {
                    val retry = doFetch(token)
                    code = retry.first
                    body = retry.second
                }
            }
            if (code !in 200..299 || body.isBlank()) {
                GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "Spotify playlist tracks HTTP $code for $playlistId")
                return@withContext JSONArray()
            }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
            val items = json.optJSONArray("items") ?: JSONArray()

            val tracks = JSONArray()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val track = item.optJSONObject("track") ?: continue

                val artistsArr = track.optJSONArray("artists")
                val artistName = if (artistsArr != null && artistsArr.length() > 0) {
                    artistsArr.optJSONObject(0)?.optString("name", "Unknown Artist").orEmpty().ifBlank { "Unknown Artist" }
                } else "Unknown Artist"

                val album = track.optJSONObject("album")
                val albumImages = album?.optJSONArray("images")
                val coverUrl = if (albumImages != null && albumImages.length() > 0) {
                    albumImages.optJSONObject(0)?.optString("url", "").orEmpty()
                } else ""

                val trackObj = JSONObject().apply {
                    put("id", track.optString("id"))
                    put("title", track.optString("name"))
                    put("artist", artistName)
                    put("album", album?.optString("name", "") ?: "")
                    put("durationMs", track.optLong("duration_ms", 0L))
                    put("coverUrl", coverUrl)
                    put("previewUrl", track.optString("preview_url", ""))
                }
                tracks.put(trackObj)
            }
            tracks
        }
    }

    suspend fun fetchLikedSongs(): JSONArray {
        return withContext(Dispatchers.IO) {
            var token = getValidToken()
            if (token.isBlank()) return@withContext JSONArray()

            // Primary: GraphQL Pathfinder fetchLibraryTracks
            val gqlTracks = SpotifyPathfinder.fetchLikedTracks(token)
            if (gqlTracks != null && gqlTracks.length() > 0) {
                GlobalLog.append(android.util.Log.INFO, "SpotifyAuth", "Loaded ${gqlTracks.length()} Spotify liked songs via GraphQL.")
                return@withContext gqlTracks
            }

            fun doFetch(bearer: String): Pair<Int, String> {
                val req = Request.Builder()
                    .url("https://api.spotify.com/v1/me/tracks?limit=50")
                    .header("User-Agent", USER_AGENT)
                    .header("Authorization", "Bearer $bearer")
                    .build()
                return httpClient.newCall(req).execute().use { res ->
                    res.code to res.body?.string().orEmpty()
                }
            }

            var (code, body) = doFetch(token)
            if (code == 401) {
                token = getValidToken(forceRefresh = true)
                if (token.isNotBlank()) {
                    val retry = doFetch(token)
                    code = retry.first
                    body = retry.second
                }
            }
            if (code !in 200..299 || body.isBlank()) {
                GlobalLog.append(android.util.Log.WARN, "SpotifyAuth", "Spotify liked songs HTTP $code")
                return@withContext JSONArray()
            }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
            val items = json.optJSONArray("items") ?: JSONArray()

            val tracks = JSONArray()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val track = item.optJSONObject("track") ?: continue

                val artistsArr = track.optJSONArray("artists")
                val artistName = if (artistsArr != null && artistsArr.length() > 0) {
                    artistsArr.optJSONObject(0)?.optString("name", "Unknown Artist").orEmpty().ifBlank { "Unknown Artist" }
                } else "Unknown Artist"

                val album = track.optJSONObject("album")
                val albumImages = album?.optJSONArray("images")
                val coverUrl = if (albumImages != null && albumImages.length() > 0) {
                    albumImages.optJSONObject(0)?.optString("url", "").orEmpty()
                } else ""

                val trackObj = JSONObject().apply {
                    put("id", track.optString("id"))
                    put("title", track.optString("name"))
                    put("artist", artistName)
                    put("album", album?.optString("name", "") ?: "")
                    put("durationMs", track.optLong("duration_ms", 0L))
                    put("coverUrl", coverUrl)
                    put("previewUrl", track.optString("preview_url", ""))
                }
                tracks.put(trackObj)
            }
            tracks
        }
    }
}
