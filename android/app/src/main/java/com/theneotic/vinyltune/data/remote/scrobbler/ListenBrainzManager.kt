package com.theneotic.vinyltune.data.remote.scrobbler

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.TimeUnit

class ListenBrainzManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("vinyltune_listenbrainz_prefs", Context.MODE_PRIVATE)

    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        const val API_SUBMIT_URL = "https://api.listenbrainz.org/1/submit-listens"
        const val API_VALIDATE_URL = "https://api.listenbrainz.org/1/validate-token"
        const val HTTP_TRANSPORT_FAILURE = -1
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        suspend fun submitListen(
            token: String,
            artist: String,
            track: String,
            album: String? = null,
            durationSeconds: Int? = null,
            startMs: Long? = null,
            endMs: Long? = null,
            listenedAtSeconds: Long = System.currentTimeMillis() / 1000L,
        ): Int = CompanionBridge.submitListen(token, artist, track, listenedAtSeconds, album, durationSeconds)
    }

    var userToken: String
        get() = prefs.getString("user_token", "") ?: ""
        set(value) = prefs.edit().putString("user_token", value.trim()).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(value) = prefs.edit().putString("username", value.trim()).apply()

    var isScrobbleEnabled: Boolean
        get() = prefs.getBoolean("scrobble_enabled", true)
        set(value) = prefs.edit().putBoolean("scrobble_enabled", value).apply()

    var isNowPlayingEnabled: Boolean
        get() = prefs.getBoolean("now_playing_enabled", true)
        set(value) = prefs.edit().putBoolean("now_playing_enabled", value).apply()

    fun isConnected(): Boolean {
        return userToken.isNotBlank()
    }

    fun disconnect() {
        prefs.edit()
            .remove("user_token")
            .remove("username")
            .apply()
        Timber.i("ListenBrainz disconnected")
    }

    suspend fun validateAndConnect(token: String, providedUser: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            if (cleanToken.isBlank()) {
                return@withContext Result.failure(Exception("Please enter your ListenBrainz User Token."))
            }

            var resolvedUsername = providedUser?.trim().orEmpty()

            try {
                val request = Request.Builder()
                    .url(API_VALIDATE_URL)
                    .get()
                    .addHeader("Authorization", "Token $cleanToken")
                    .addHeader("User-Agent", "Vinyltune/1.0 (Android)")
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string() ?: ""
                val json = JSONObject(body)

                if (json.has("valid")) {
                    val valid = json.getBoolean("valid")
                    if (!valid) {
                        val msg = json.optString("message", "Invalid ListenBrainz token")
                        return@withContext Result.failure(Exception(msg))
                    }
                    if (json.has("user_name")) {
                        resolvedUsername = json.getString("user_name")
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "Token validation warning, proceeding with token")
            }

            userToken = cleanToken
            if (resolvedUsername.isNotBlank()) {
                username = resolvedUsername
            }
            Timber.i("ListenBrainz connected as @$resolvedUsername")
            Result.success(resolvedUsername.ifBlank { "User" })
        }

    suspend fun updateNowPlaying(
        artist: String,
        track: String,
        album: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConnected() || !isNowPlayingEnabled) return@withContext Result.success(Unit)

        try {
            val metadata = JSONObject().apply {
                put("artist_name", artist.ifBlank { "Unknown Artist" })
                put("track_name", track.ifBlank { "Unknown Track" })
                if (!album.isNullOrBlank()) put("release_name", album)
            }

            val payloadItem = JSONObject().apply {
                put("track_metadata", metadata)
            }

            val payloadArray = JSONArray().apply {
                put(payloadItem)
            }

            val rootJson = JSONObject().apply {
                put("listen_type", "playing_now")
                put("payload", payloadArray)
            }

            val request = Request.Builder()
                .url(API_SUBMIT_URL)
                .post(rootJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .addHeader("Authorization", "Token $userToken")
                .addHeader("User-Agent", "Vinyltune/1.0 (Android)")
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Timber.w("ListenBrainz updateNowPlaying response code: ${response.code}")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.w(e, "ListenBrainz updateNowPlaying network error")
            Result.failure(e)
        }
    }

    suspend fun scrobble(
        artist: String,
        track: String,
        timestampSec: Long,
        album: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!isConnected() || !isScrobbleEnabled) return@withContext Result.success(false)

        try {
            val metadata = JSONObject().apply {
                put("artist_name", artist.ifBlank { "Unknown Artist" })
                put("track_name", track.ifBlank { "Unknown Track" })
                if (!album.isNullOrBlank()) put("release_name", album)
            }

            val payloadItem = JSONObject().apply {
                put("listened_at", timestampSec)
                put("track_metadata", metadata)
            }

            val payloadArray = JSONArray().apply {
                put(payloadItem)
            }

            val rootJson = JSONObject().apply {
                put("listen_type", "single")
                put("payload", payloadArray)
            }

            val request = Request.Builder()
                .url(API_SUBMIT_URL)
                .post(rootJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .addHeader("Authorization", "Token $userToken")
                .addHeader("User-Agent", "Vinyltune/1.0 (Android)")
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                Timber.i("ListenBrainz scrobble successful: $artist - $track")
                Result.success(true)
            } else {
                val err = "ListenBrainz scrobble failed code ${response.code}"
                Timber.w(err)
                Result.failure(Exception(err))
            }
        } catch (e: Exception) {
            Timber.w(e, "ListenBrainz scrobble error")
            Result.failure(e)
        }
    }

    suspend fun submitListenStaticCompat() = Unit

    object CompanionBridge {
        suspend fun submitListen(
            token: String,
            artist: String,
            track: String,
            timestamp: Long,
            album: String? = null,
            duration: Int? = null,
        ): Int = withContext(Dispatchers.IO) {
            val metadata = JSONObject().apply {
                put("artist_name", artist.ifBlank { "Unknown Artist" })
                put("track_name", track.ifBlank { "Unknown Track" })
                if (!album.isNullOrBlank()) put("release_name", album)
                if (duration != null && duration > 0) put("additional_info", JSONObject().put("duration", duration))
            }
            val payloadItem = JSONObject().apply {
                put("listened_at", timestamp)
                put("track_metadata", metadata)
            }
            val rootJson = JSONObject().apply {
                put("listen_type", "single")
                put("payload", JSONArray().put(payloadItem))
            }
            val req = Request.Builder()
                .url(API_SUBMIT_URL)
                .post(rootJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .addHeader("Authorization", "Token ${token.trim()}")
                .addHeader("User-Agent", "Vinyltune/5.2.0")
                .build()
            val c = com.theneotic.vinyltune.data.Http.client.newBuilder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
            c.newCall(req).execute().use { it.code }
        }
    }
}
