package com.theneotic.vinyltune.data.remote.auth

import android.content.Context
import com.theneotic.vinyltune.core.database.VinyltuneDatabase
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.PlaylistSongCrossRef
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * YouTubeSyncManager orchestrates seamless YouTube Music library and playlist syncing.
 * It queries YouTube Music's Innertube endpoints using authenticated SAPISID cookies,
 * synchronizes user playlists, liked tracks, and history, and commits them to Room.
 */
class YouTubeSyncManager(
    private val context: Context,
    private val database: VinyltuneDatabase
) {

    private val httpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val ORIGIN = "https://music.youtube.com"
        private const val REFERER = "https://music.youtube.com/"
        private const val INNERTUBE_API_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val CLIENT_NAME = "WEB_REMIX"
        private const val CLIENT_NAME_ID = "67"
        private const val CLIENT_VERSION = "1.20250101.01.00"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val PLAYLIST_BROWSE_IDS = listOf(
            "FEmusic_liked_playlists",
            "FEmusic_library_playlists",
            "FEmusic_library_privately_owned_releases",
        )
        private val SKIP_PLAYLIST_IDS = setOf("LM", "SE", "VLLM", "VLSE")
    }

    /** Last error encountered during sync, for UI display. */
    @Volatile
    var lastError: String? = null
        private set

    suspend fun syncLibrary(
        cookies: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): Result<SyncSummary> = withContext(Dispatchers.IO) {
        lastError = null
        runCatching {
            val cleanCookies = cookies.trim()
            if (cleanCookies.isBlank()) {
                val msg = "Missing YouTube Music cookies — please sign in again."
                lastError = msg
                throw IllegalStateException(msg)
            }
            if (extractSapisid(cleanCookies) == null) {
                val msg = "Session cookie is missing SAPISID — please sign in again."
                lastError = msg
                throw IllegalStateException(msg)
            }

            GlobalLog.append(android.util.Log.INFO, "YouTubeSync", "Initiating full YouTube Music library sync...")

            val errors = mutableListOf<String>()

            // 1. Fetch user account details
            val accountInfo = fetchAccountInfo(cleanCookies, visitorData)
            if (accountInfo != null) {
                database.youtubeAccountDao().upsertAccount(
                    YouTubeAccountEntity(
                        email = accountInfo.email,
                        name = accountInfo.name,
                        channelHandle = accountInfo.channelHandle,
                        avatarUrl = accountInfo.avatarUrl,
                        cookie = cleanCookies,
                        dataSyncId = dataSyncId,
                        visitorData = visitorData,
                        isActive = true,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                )
            } else {
                val acctErr = lastError
                if (!acctErr.isNullOrBlank()) {
                    GlobalLog.append(android.util.Log.WARN, "YouTubeSync", "Account profile fetch failed: $acctErr")
                }
            }

            // 2. Sync Liked Songs
            val likedResult = runCatching { syncLikedSongs(cleanCookies, visitorData, dataSyncId) }
            val likedCount = likedResult.getOrElse { err ->
                val msg = "Liked songs: ${err.message ?: "failed"}"
                errors.add(msg)
                GlobalLog.append(android.util.Log.WARN, "YouTubeSync", msg)
                0
            }

            // 3. Sync User Playlists
            val playlistsResult = runCatching { syncPlaylists(cleanCookies, visitorData, dataSyncId) }
            val playlistCount = playlistsResult.getOrElse { err ->
                val msg = "Playlists: ${err.message ?: "failed"}"
                errors.add(msg)
                GlobalLog.append(android.util.Log.WARN, "YouTubeSync", msg)
                0
            }

            if (errors.isNotEmpty() && likedCount == 0 && playlistCount == 0) {
                val combined = errors.joinToString(" · ")
                lastError = combined
                throw IllegalStateException(combined)
            }

            val summary = SyncSummary(
                accountName = accountInfo?.name ?: "Vinyltune Listener",
                accountEmail = accountInfo?.email ?: "",
                likedSongsSynced = likedCount,
                playlistsSynced = playlistCount,
                warnings = errors
            )
            lastError = errors.takeIf { it.isNotEmpty() }?.joinToString(" · ")

            GlobalLog.append(android.util.Log.INFO, "YouTubeSync", "Library sync completed: $summary")
            summary
        }.onFailure { err ->
            if (lastError.isNullOrBlank()) lastError = err.message ?: "YouTube sync failed"
        }
    }

    suspend fun fetchUserPlaylists(
        cookies: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): Result<List<SyncedPlaylistItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCookies = cookies.trim()
            if (cleanCookies.isBlank() || extractSapisid(cleanCookies) == null) {
                throw IllegalStateException("Missing YouTube Music auth cookie (SAPISID). Please sign in again.")
            }
            val collected = linkedMapOf<String, SyncedPlaylistItem>()
            var lastBrowseError: String? = null

            for (browseId in PLAYLIST_BROWSE_IDS) {
                val found = runCatching {
                    fetchPlaylistsFromBrowseId(cleanCookies, browseId, visitorData, dataSyncId)
                }.onFailure { err ->
                    lastBrowseError = err.message
                    GlobalLog.append(android.util.Log.WARN, "YouTubeSync", "fetchPlaylists($browseId) failed: ${err.message}")
                }.getOrDefault(emptyList())

                for (pl in found) {
                    if (pl.playlistId !in collected) {
                        collected[pl.playlistId] = pl
                    }
                }
                if (collected.isNotEmpty() && browseId == "FEmusic_liked_playlists") {
                    break
                }
            }

            if (collected.isEmpty() && !lastBrowseError.isNullOrBlank()) {
                lastError = lastBrowseError
                throw IllegalStateException(lastBrowseError)
            }
            collected.values.toList()
        }
    }

    private fun extractSapisid(cookies: String): String? =
        extractCookie(cookies, "SAPISID")
            ?: extractCookie(cookies, "__Secure-3PAPISID")
            ?: extractCookie(cookies, "__Secure-1PAPISID")

    private fun buildAuthorizedRequestBuilder(
        url: String,
        cookies: String,
        visitorData: String? = null
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "*/*")
            .addHeader("Accept-Language", "en-US,en;q=0.9")
            .addHeader("Content-Type", "application/json")
            .addHeader("Cookie", cookies)
            .addHeader("Origin", ORIGIN)
            .addHeader("Referer", REFERER)
            .addHeader("X-Origin", ORIGIN)
            .addHeader("X-Goog-AuthUser", "0")
            .addHeader("X-YouTube-Client-Name", CLIENT_NAME_ID)
            .addHeader("X-YouTube-Client-Version", CLIENT_VERSION)

        if (!visitorData.isNullOrBlank()) {
            builder.addHeader("X-Goog-Visitor-Id", visitorData)
        }

        val sapisid = extractSapisid(cookies)
        if (!sapisid.isNullOrBlank()) {
            val hash = generateSapisidHash(sapisid, ORIGIN)
            builder.addHeader("Authorization", "SAPISIDHASH $hash")
        }
        return builder
    }

    private fun fetchAccountInfo(cookies: String, visitorData: String? = null): AccountProfile? {
        if (extractSapisid(cookies) == null) return null

        val req = buildAuthorizedRequestBuilder(
            url = "https://music.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false",
            cookies = cookies,
            visitorData = visitorData
        )
            .post("{\"context\":{\"client\":{\"clientName\":\"$CLIENT_NAME\",\"clientVersion\":\"$CLIENT_VERSION\"}}}".toRequestBody("application/json".toMediaType()))
            .build()

        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    lastError = "YouTube account HTTP ${resp.code}"
                    GlobalLog.append(android.util.Log.WARN, "YouTubeSync", "fetchAccountInfo HTTP ${resp.code}")
                    return null
                }
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val actions = json.optJSONArray("actions")
                if (actions != null && actions.length() > 0) {
                    val renderer = actions.getJSONObject(0).optJSONObject("openPopupAction")
                        ?.optJSONObject("popup")
                        ?.optJSONObject("multiPageMenuRenderer")
                        ?.optJSONObject("header")
                        ?.optJSONObject("activeAccountHeaderRenderer")
                    if (renderer != null) {
                        val name = renderer.optJSONObject("accountName")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Listener"
                        val handle = renderer.optJSONObject("channelHandle")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: ""
                        val email = renderer.optJSONObject("email")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: ""
                        val avatar = renderer.optJSONObject("accountPhoto")?.optJSONArray("thumbnails")?.let { thumbs ->
                            if (thumbs.length() > 0) thumbs.getJSONObject(thumbs.length() - 1).optString("url") else null
                        }
                        return AccountProfile(name, email, handle, avatar)
                    }
                }
            }
        } catch (e: Exception) {
            lastError = "Account fetch error: ${e.message}"
            GlobalLog.append(android.util.Log.WARN, "YouTubeSync", "fetchAccountInfo exception: ${e.message}")
        }
        return null
    }

    private suspend fun syncLikedSongs(
        cookies: String,
        visitorData: String?,
        dataSyncId: String?
    ): Int {
        val payload = JSONObject().apply {
            put("browseId", "VLLM")
            put("context", createClientContext(visitorData, dataSyncId))
        }

        val items = executeBrowseRequest(cookies, payload, visitorData, dataSyncId)
        var count = 0
        val songEntities = mutableListOf<SongEntity>()

        for (item in items) {
            val song = SongEntity(
                songId = item.id,
                title = item.title,
                artistId = null,
                artistName = item.artist,
                albumTitle = item.album,
                durationMs = item.durationMs,
                coverUrl = item.coverUrl,
                audioUrl = "https://www.youtube.com/watch?v=${item.id}",
                isLiked = true,
                inLibrary = true,
                lastPlayedAt = System.currentTimeMillis()
            )
            songEntities.add(song)
            count++
        }

        if (songEntities.isNotEmpty()) {
            database.songDao().upsertSongsPreservingUserState(songEntities)
        }
        return count
    }

    private suspend fun syncPlaylists(
        cookies: String,
        visitorData: String?,
        dataSyncId: String?
    ): Int {
        val playlists = fetchUserPlaylists(cookies, visitorData, dataSyncId).getOrThrow()
        var count = 0

        for (pl in playlists) {
            database.playlistDao().upsertPlaylist(
                PlaylistEntity(
                    playlistId = pl.playlistId,
                    name = pl.title,
                    coverUrl = pl.coverUrl,
                    createdAt = System.currentTimeMillis()
                )
            )

            // Fetch songs inside this synced playlist
            try {
                val browsePlaylistId = when {
                    pl.playlistId.startsWith("VL") || pl.playlistId.startsWith("FE") -> pl.playlistId
                    else -> "VL${pl.playlistId}"
                }
                val plTrackPayload = JSONObject().apply {
                    put("browseId", browsePlaylistId)
                    put("context", createClientContext(visitorData, dataSyncId))
                }
                val plTracks = executeBrowseRequest(cookies, plTrackPayload, visitorData, dataSyncId)
                if (plTracks.isNotEmpty()) {
                    val songEntities = mutableListOf<SongEntity>()
                    val crossRefs = mutableListOf<PlaylistSongCrossRef>()
                    plTracks.forEachIndexed { pos, trackItem ->
                        songEntities.add(
                            SongEntity(
                                songId = trackItem.id,
                                title = trackItem.title,
                                artistId = null,
                                artistName = trackItem.artist,
                                albumTitle = trackItem.album,
                                durationMs = trackItem.durationMs,
                                coverUrl = trackItem.coverUrl,
                                audioUrl = "https://www.youtube.com/watch?v=${trackItem.id}",
                                inLibrary = true
                            )
                        )
                        crossRefs.add(
                            PlaylistSongCrossRef(
                                playlistId = pl.playlistId,
                                songId = trackItem.id,
                                position = pos
                            )
                        )
                    }
                    database.songDao().upsertSongsPreservingUserState(songEntities)
                    database.playlistDao().addSongsToPlaylist(crossRefs)
                }
            } catch (e: Exception) {
                GlobalLog.append(android.util.Log.WARN, "YouTubeSync", "Track sync error for ${pl.playlistId}: ${e.message}")
            }

            count++
        }
        return count
    }

    private fun fetchPlaylistsFromBrowseId(
        cookies: String,
        browseId: String,
        visitorData: String?,
        dataSyncId: String?
    ): List<SyncedPlaylistItem> {
        val collected = linkedMapOf<String, SyncedPlaylistItem>()
        var continuationToken: String? = null
        var pages = 0

        do {
            val requestUrl = if (continuationToken.isNullOrBlank()) {
                INNERTUBE_API_URL
            } else {
                "https://music.youtube.com/youtubei/v1/browse?continuation=$continuationToken&prettyPrint=false"
            }

            val bodyJson = JSONObject().apply {
                put("context", createClientContext(visitorData, dataSyncId))
                if (continuationToken.isNullOrBlank()) {
                    put("browseId", browseId)
                } else {
                    put("continuation", continuationToken)
                }
            }

            val req = buildAuthorizedRequestBuilder(requestUrl, cookies, visitorData)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val snippet = body.take(180).replace("\n", " ").trim()
                    val msg = when (resp.code) {
                        401, 403 -> "YouTube auth expired (HTTP ${resp.code}) — please sign in again"
                        else -> "YouTube Music HTTP ${resp.code} ($browseId)${if (snippet.isNotBlank()) ": $snippet" else ""}"
                    }
                    if (pages == 0) {
                        throw IllegalStateException(msg)
                    } else {
                        GlobalLog.append(android.util.Log.WARN, "YouTubeSync", msg)
                        return@use
                    }
                }
                val json = JSONObject(body)
                parsePlaylistItems(json, collected)
                continuationToken = extractContinuationToken(json)
                pages++
            }
        } while (!continuationToken.isNullOrBlank() && pages < 10)

        return collected.values.toList()
    }

    private fun parsePlaylistItems(node: Any, out: MutableMap<String, SyncedPlaylistItem>) {
        if (node is JSONObject) {
            // 1. Standard grid / carousel playlist card
            val twoRow = node.optJSONObject("musicTwoRowItemRenderer")
            if (twoRow != null) {
                val browseId = twoRow.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    .orEmpty()
                if (isValidPlaylistBrowseId(browseId) && browseId !in out) {
                    val title = twoRow.optJSONObject("title")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        .orEmpty()
                        .ifBlank { "Playlist" }
                    val coverUrl = twoRow.optJSONObject("thumbnailRenderer")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                        ?.let { thumbs ->
                            if (thumbs.length() > 0) thumbs.getJSONObject(thumbs.length() - 1).optString("url") else null
                        }
                    out[browseId] = SyncedPlaylistItem(browseId, title, coverUrl)
                }
                return
            }

            // 2. Shelf list playlist row
            val rowItem = node.optJSONObject("musicResponsiveListItemRenderer")
            if (rowItem != null) {
                val browseId = rowItem.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    .orEmpty()
                if (isValidPlaylistBrowseId(browseId) && browseId !in out) {
                    val title = rowItem.optJSONArray("flexColumns")
                        ?.optJSONObject(0)
                        ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        .orEmpty()
                        .ifBlank { "Playlist" }
                    val coverUrl = rowItem.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                        ?.let { thumbs ->
                            if (thumbs.length() > 0) thumbs.getJSONObject(thumbs.length() - 1).optString("url") else null
                        }
                    out[browseId] = SyncedPlaylistItem(browseId, title, coverUrl)
                }
                return
            }

            for (key in node.keys()) {
                parsePlaylistItems(node.get(key), out)
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                parsePlaylistItems(node.get(i), out)
            }
        }
    }

    private fun isValidPlaylistBrowseId(browseId: String): Boolean {
        if (browseId.isBlank()) return false
        if (browseId in SKIP_PLAYLIST_IDS) return false
        return browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("OLAK") || browseId.startsWith("MPRE")
    }

    private fun executeBrowseRequest(
        cookies: String,
        payload: JSONObject,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<SyncedTrackItem> {
        val results = mutableListOf<SyncedTrackItem>()
        var continuationToken: String? = null
        var pages = 0

        do {
            val requestUrl = if (continuationToken.isNullOrBlank()) {
                INNERTUBE_API_URL
            } else {
                "https://music.youtube.com/youtubei/v1/browse?continuation=$continuationToken&prettyPrint=false"
            }

            val bodyJson = if (continuationToken.isNullOrBlank()) {
                payload
            } else {
                JSONObject().apply {
                    put("context", createClientContext(visitorData, dataSyncId))
                    put("continuation", continuationToken)
                }
            }

            val req = buildAuthorizedRequestBuilder(requestUrl, cookies, visitorData)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val snippet = body.take(180).replace("\n", " ").trim()
                    val msg = when (resp.code) {
                        401, 403 -> "YouTube auth expired (HTTP ${resp.code}) — please sign in again"
                        else -> "YouTube browse HTTP ${resp.code}${if (snippet.isNotBlank()) ": $snippet" else ""}"
                    }
                    GlobalLog.append(android.util.Log.WARN, "YouTubeSync", msg)
                    if (pages == 0) {
                        throw IllegalStateException(msg)
                    }
                    return@use
                }
                val json = JSONObject(body)
                parseMusicResponsiveItems(json, results)
                continuationToken = extractContinuationToken(json)
                pages++
            }
        } while (!continuationToken.isNullOrBlank() && pages < 15 && results.size < 1500)
        return results
    }

    private fun extractContinuationToken(node: Any): String? {
        if (node is JSONObject) {
            if (node.has("continuationEndpoint")) {
                val token = node.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")
                if (!token.isNullOrBlank()) return token
            }
            if (node.has("nextContinuationData")) {
                val token = node.optJSONObject("nextContinuationData")?.optString("continuation")
                if (!token.isNullOrBlank()) return token
            }
            for (key in node.keys()) {
                val found = extractContinuationToken(node.get(key))
                if (found != null) return found
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                val found = extractContinuationToken(node.get(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun parseMusicResponsiveItems(node: Any, results: MutableList<SyncedTrackItem>) {
        if (node is JSONObject) {
            if (node.has("musicResponsiveListItemRenderer")) {
                val item = node.getJSONObject("musicResponsiveListItemRenderer")
                val videoId = item.optJSONObject("playlistItemData")?.optString("videoId")
                    ?: item.optJSONObject("overlay")
                        ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("musicPlayButtonRenderer")
                        ?.optJSONObject("playNavigationEndpoint")
                        ?.optJSONObject("watchEndpoint")
                        ?.optString("videoId")

                if (!videoId.isNullOrBlank()) {
                    val flexCols = item.optJSONArray("flexColumns")
                    var title = "Unknown Track"
                    var artist = "Unknown Artist"
                    var album: String? = null

                    if (flexCols != null && flexCols.length() > 0) {
                        val col0 = flexCols.getJSONObject(0)
                        title = col0.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                            ?.optJSONArray("runs")
                            ?.optJSONObject(0)
                            ?.optString("text") ?: "Unknown Track"

                        if (flexCols.length() > 1) {
                            val col1Runs = flexCols.getJSONObject(1)
                                .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                ?.optJSONObject("text")
                                ?.optJSONArray("runs")
                            if (col1Runs != null && col1Runs.length() > 0) {
                                artist = col1Runs.getJSONObject(0).optString("text")
                                if (col1Runs.length() > 2) {
                                    album = col1Runs.getJSONObject(2).optString("text")
                                }
                            }
                        }
                    }

                    val cover = item.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                        ?.let { thumbs ->
                            if (thumbs.length() > 0) thumbs.getJSONObject(thumbs.length() - 1).optString("url") else null
                        }

                    results.add(
                        SyncedTrackItem(
                            id = videoId,
                            title = title,
                            artist = artist,
                            album = album,
                            coverUrl = cover,
                            durationMs = 210000L
                        )
                    )
                }
            } else {
                for (key in node.keys()) {
                    parseMusicResponsiveItems(node.get(key), results)
                }
            }
        } else if (node is JSONArray) {
            for (i in 0 until node.length()) {
                parseMusicResponsiveItems(node.get(i), results)
            }
        }
    }

    private fun createClientContext(visitorData: String?, dataSyncId: String?): JSONObject {
        return JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", CLIENT_NAME)
                put("clientVersion", CLIENT_VERSION)
                put("hl", "en")
                put("gl", "US")
                if (!visitorData.isNullOrBlank()) {
                    put("visitorData", visitorData)
                }
            })
            if (!dataSyncId.isNullOrBlank()) {
                put("user", JSONObject().apply {
                    put("dataSyncId", dataSyncId)
                })
            }
        }
    }

    private fun extractCookie(cookieString: String, name: String): String? {
        val parts = cookieString.split(";")
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.startsWith("$name=")) {
                return trimmed.substring(name.length + 1)
            }
        }
        return null
    }

    private fun generateSapisidHash(sapisid: String, origin: String): String {
        val timestamp = System.currentTimeMillis() / 1000L
        val input = "$timestamp $sapisid $origin"
        val md = MessageDigest.getInstance("SHA-1")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "${timestamp}_$hex"
    }

    data class AccountProfile(
        val name: String,
        val email: String,
        val channelHandle: String,
        val avatarUrl: String?
    )

    data class SyncedTrackItem(
        val id: String,
        val title: String,
        val artist: String,
        val album: String?,
        val coverUrl: String?,
        val durationMs: Long
    )

    data class SyncedPlaylistItem(
        val playlistId: String,
        val title: String,
        val coverUrl: String?
    )

    data class SyncSummary(
        val accountName: String,
        val accountEmail: String,
        val likedSongsSynced: Int,
        val playlistsSynced: Int,
        val warnings: List<String> = emptyList()
    )
}
