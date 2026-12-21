package com.theneotic.vinyltune.data.remote.auth

import com.theneotic.vinyltune.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor

/**
 * Internal Spotify web-player client using:
 * 1. TOTP-authenticated `/api/token` via community-rotated `nuances.json` + `/api/server-time`
 * 2. GraphQL Pathfinder API (`api-partner.spotify.com/pathfinder/v2/query`) with persisted-query hashes
 */
object SpotifyPathfinder {
    private const val TOKEN_URL = "https://open.spotify.com/api/token"
    private const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
    private const val GQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val NUANCE_URL =
        "https://gist.githubusercontent.com/sonic-liberation/22ed9c6ba463899e933427f7de1f0eef/raw/nuances.json"
    private const val NUANCE_TTL_NANOS = 5L * 60L * 1_000_000_000L
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client by lazy {
        Http.client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    // Persisted GraphQL query hashes
    private val hashes = mapOf(
        "profileAttributes" to "53bcb064f6cd18c23f752bc324a791194d20df612d8e1239c735144ab0399ced",
        "libraryV3" to "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3",
        "fetchPlaylist" to "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763",
        "fetchLibraryTracks" to "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
    )

    private data class Nuance(val secret: String, val version: Int)
    private data class CachedNuance(val value: Nuance, val fetchedAtNanos: Long)

    private val nuanceMutex = Mutex()
    private var cachedNuance: CachedNuance? = null

    data class TokenResult(val accessToken: String, val expiresAtMs: Long)

    suspend fun fetchTotpAccessToken(spDc: String, spKey: String = ""): TokenResult? =
        withContext(Dispatchers.IO) {
            if (spDc.isBlank()) return@withContext null
            runCatching {
                val nuance = fetchNuance() ?: return@runCatching null
                val serverTime = fetchServerTime() ?: return@runCatching null
                val totp = generateTotp(nuance.secret, serverTime)
                val url = "$TOKEN_URL?reason=transport&productType=web-player&totp=$totp&totpServer=$totp&totpVer=${nuance.version}"
                val cookie = if (spKey.isNotBlank()) "sp_dc=$spDc; sp_key=$spKey" else "sp_dc=$spDc"

                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Cookie", cookie)
                    .build()

                val body = client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    res.body?.string().orEmpty()
                }
                val json = JSONObject(body)
                val isAnon = json.optBoolean("isAnonymous", true)
                val token = json.optString("accessToken", "")
                val expires = json.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 3_500_000L)
                if (isAnon || token.isBlank()) null else TokenResult(token, expires)
            }.getOrNull()
        }

    suspend fun fetchProfile(bearer: String): JSONObject? = withContext(Dispatchers.IO) {
        val data = gqlQuery(bearer, "profileAttributes", JSONObject()) ?: return@withContext null
        val profile = data.optJSONObject("me")?.optJSONObject("profile") ?: return@withContext null
        val name = profile.optString("name", profile.optString("username", "Spotify Listener"))
        val avatar = profile.optJSONObject("avatar")?.optJSONArray("sources")
            ?.optJSONObject(0)?.optString("url", "").orEmpty()
        JSONObject().apply {
            put("display_name", name)
            put("avatar_url", avatar)
        }
    }

    suspend fun fetchPlaylists(bearer: String, limit: Int = 50, offset: Int = 0): JSONArray? = withContext(Dispatchers.IO) {
        val vars = JSONObject().apply {
            put("filters", JSONArray().put("Playlists"))
            put("order", JSONObject.NULL)
            put("textFilter", "")
            put(
                "features",
                JSONArray()
                    .put("LIKED_SONGS")
                    .put("YOUR_EPISODES_V2")
                    .put("PRERELEASES")
                    .put("EVENTS")
            )
            put("limit", limit)
            put("offset", offset)
            put("flatten", true)
            put("expandedFolders", JSONArray())
            put("folderUri", JSONObject.NULL)
            put("includeFoldersWhenFlattening", false)
        }
        val data = gqlQuery(bearer, "libraryV3", vars) ?: return@withContext null
        val items = data.optJSONObject("me")?.optJSONObject("libraryV3")?.optJSONArray("items")
            ?: return@withContext null

        val result = JSONArray()
        for (i in 0 until items.length()) {
            val wrapper = items.optJSONObject(i)?.optJSONObject("item") ?: continue
            val wrapperType = wrapper.optString("__typename", "")
            if (wrapperType.isNotEmpty() && wrapperType != "PlaylistResponseWrapper") continue
            val itemData = wrapper.optJSONObject("data") ?: continue
            val dataType = itemData.optString("__typename", "")
            if (dataType.isNotEmpty() && dataType != "Playlist") continue

            val uri = wrapper.optString("_uri", "")
                .ifBlank { wrapper.optString("uri", "") }
                .ifBlank { itemData.optString("uri", "") }
            if (!uri.startsWith("spotify:playlist:") && !uri.contains(":collection")) continue

            val id = uri.substringAfterLast(":")
            val name = itemData.optString("name", "").ifBlank { "Untitled Playlist" }
            val coverUrl = extractPlaylistCoverUrl(itemData.optJSONObject("images"))
            result.put(
                JSONObject().apply {
                    put("id", id)
                    put("name", name)
                    put("description", itemData.optString("description", ""))
                    put("tracksCount", extractPlaylistTrackCount(itemData))
                    put("coverUrl", coverUrl)
                    put("uri", uri)
                }
            )
        }
        result
    }

    suspend fun fetchPlaylistTracks(bearer: String, playlistId: String, limit: Int = 100, offset: Int = 0): JSONArray? =
        withContext(Dispatchers.IO) {
            val vars = JSONObject().apply {
                put("uri", "spotify:playlist:$playlistId")
                put("offset", offset)
                put("limit", limit)
                put("enableWatchFeedEntrypoint", false)
            }
            val data = gqlQuery(bearer, "fetchPlaylist", vars) ?: return@withContext null
            val items = data.optJSONObject("playlistV2")
                ?.optJSONObject("content")
                ?.optJSONArray("items")
                ?: return@withContext null

            val tracks = JSONArray()
            for (i in 0 until items.length()) {
                val itemWrapper = items.optJSONObject(i)?.optJSONObject("itemV2") ?: continue
                val track = itemWrapper.optJSONObject("data") ?: continue
                val wrapperUri = itemWrapper.optString("_uri", "").ifBlank { itemWrapper.optString("uri", "") }
                parseTrackObject(track, wrapperUri)?.let { tracks.put(it) }
            }
            tracks
        }

    suspend fun fetchLikedTracks(bearer: String, limit: Int = 50, offset: Int = 0): JSONArray? =
        withContext(Dispatchers.IO) {
            val vars = JSONObject().apply {
                put("offset", offset)
                put("limit", limit)
            }
            val data = gqlQuery(bearer, "fetchLibraryTracks", vars) ?: return@withContext null
            val items = data.optJSONObject("me")
                ?.optJSONObject("library")
                ?.optJSONObject("tracks")
                ?.optJSONArray("items")
                ?: return@withContext null

            val tracks = JSONArray()
            for (i in 0 until items.length()) {
                val trackWrapper = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                val trackData = trackWrapper.optJSONObject("data") ?: continue
                val wrapperUri = trackWrapper.optString("_uri", "").ifBlank { trackWrapper.optString("uri", "") }
                parseTrackObject(trackData, wrapperUri)?.let { tracks.put(it) }
            }
            tracks
        }

    private fun parseTrackObject(trackData: JSONObject, uriOverride: String = ""): JSONObject? {
        val uri = uriOverride
            .ifBlank { trackData.optString("uri", "") }
            .ifBlank { trackData.optString("_uri", "") }
        if (!uri.startsWith("spotify:track:")) return null

        val artistName = trackData.optJSONObject("artists")?.optJSONArray("items")
            ?.optJSONObject(0)?.optJSONObject("profile")?.optString("name", "Unknown Artist")
            ?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"
        val album = trackData.optJSONObject("albumOfTrack")
        val coverUrl = album?.optJSONObject("coverArt")?.optJSONArray("sources")
            ?.optJSONObject(0)?.optString("url", "").orEmpty()
        return JSONObject().apply {
            put("id", uri.substringAfterLast(":"))
            put("title", trackData.optString("name", ""))
            put("artist", artistName)
            put("album", album?.optString("name", "").orEmpty())
            put("durationMs", extractTrackDurationMs(trackData))
            put("coverUrl", coverUrl)
            put("previewUrl", "")
        }
    }

    private fun extractTrackDurationMs(trackData: JSONObject): Long {
        trackData.optJSONObject("duration")?.optLong("totalMilliseconds", 0L)?.takeIf { it > 0L }?.let { return it }
        trackData.optJSONObject("trackDuration")?.optLong("totalMilliseconds", 0L)?.takeIf { it > 0L }?.let { return it }
        trackData.optLong("durationMs", 0L).takeIf { it > 0L }?.let { return it }
        trackData.optLong("duration_ms", 0L).takeIf { it > 0L }?.let { return it }
        trackData.optLong("duration", 0L).takeIf { it > 0L }?.let { return it * 1000L }
        return 0L
    }

    private fun extractPlaylistTrackCount(data: JSONObject): Int {
        data.optJSONObject("content")?.optInt("totalCount", -1)?.takeIf { it >= 0 }?.let { return it }
        data.optJSONObject("contents")?.optInt("totalCount", -1)?.takeIf { it >= 0 }?.let { return it }
        data.optJSONObject("tracks")?.optInt("totalCount", -1)?.takeIf { it >= 0 }?.let { return it }
        data.optJSONObject("tracksV2")?.optInt("totalCount", -1)?.takeIf { it >= 0 }?.let { return it }
        data.optInt("totalCount", -1).takeIf { it >= 0 }?.let { return it }
        data.optInt("trackCount", -1).takeIf { it >= 0 }?.let { return it }
        data.optInt("numTracks", -1).takeIf { it >= 0 }?.let { return it }
        return 0
    }

    private fun extractPlaylistCoverUrl(imagesObj: JSONObject?): String {
        val items = imagesObj?.optJSONArray("items") ?: return ""
        for (i in 0 until items.length()) {
            val sources = items.optJSONObject(i)?.optJSONArray("sources") ?: continue
            for (j in 0 until sources.length()) {
                val url = sources.optJSONObject(j)?.optString("url", "").orEmpty()
                if (url.isNotBlank()) return url
            }
        }
        return ""
    }

    private fun gqlQuery(bearer: String, operationName: String, variables: JSONObject): JSONObject? {
        val hash = hashes[operationName] ?: return null
        val payload = JSONObject().apply {
            put("operationName", operationName)
            put("variables", variables)
            put(
                "extensions",
                JSONObject().put(
                    "persistedQuery",
                    JSONObject().put("version", 1).put("sha256Hash", hash)
                )
            )
        }
        val req = Request.Builder()
            .url(GQL_URL)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("Authorization", "Bearer $bearer")
            .header("User-Agent", USER_AGENT)
            .header("app-platform", "WebPlayer")
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/")
            .header("Accept", "application/json")
            .build()

        return runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string().orEmpty()
                JSONObject(body).optJSONObject("data")
            }
        }.getOrNull()
    }

    private suspend fun fetchNuance(): Nuance? = nuanceMutex.withLock {
        val now = System.nanoTime()
        val cached = cachedNuance
        if (cached != null && now - cached.fetchedAtNanos < NUANCE_TTL_NANOS) {
            return@withLock cached.value
        }
        runCatching {
            val req = Request.Builder()
                .url(NUANCE_URL)
                .header("User-Agent", USER_AGENT)
                .build()
            val body = client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching cached?.value
                res.body?.string().orEmpty()
            }
            val arr = JSONArray(body)
            var best: Nuance? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val s = obj.optString("s", "")
                val v = obj.optInt("v", 0)
                if (v > 0 && s.isNotBlank() && s.all { it == '=' || it.uppercaseChar() in "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567" }) {
                    if (best == null || v > best.version) best = Nuance(s, v)
                }
            }
            if (best != null) {
                cachedNuance = CachedNuance(best, now)
            }
            best ?: cached?.value
        }.getOrNull()
    }

    private fun fetchServerTime(): Long? = runCatching {
        val req = Request.Builder()
            .url(SERVER_TIME_URL)
            .header("User-Agent", USER_AGENT)
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching null
            res.body?.string().orEmpty()
        }
        JSONObject(body).optLong("serverTime", 0L).takeIf { it > 0L }
    }.getOrNull()

    private fun generateTotp(secret: String, serverTimeSec: Long): String {
        val key = base32Decode(secret)
        var step = floor(serverTimeSec.toDouble() / 30.0).toLong()
        val timeBytes = ByteArray(8)
        for (i in 7 downTo 0) {
            timeBytes[i] = (step and 0xFF).toByte()
            step = step shr 8
        }
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(timeBytes)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val code =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        return (code % 1_000_000).toString().padStart(6, '0')
    }

    private fun base32Decode(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val cleaned = input.uppercase().replace("=", "")
        val out = ArrayList<Byte>(cleaned.length * 5 / 8 + 1)
        var buffer = 0
        var bits = 0
        for (ch in cleaned) {
            val idx = alphabet.indexOf(ch)
            if (idx < 0) continue
            buffer = (buffer shl 5) or idx
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
