package com.theneotic.vinyltune.data.remote.scrobbler

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class LastFmManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("vinyltune_lastfm_prefs", Context.MODE_PRIVATE)

    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        const val DEFAULT_API_KEY = "d8c6000a28a61040275c4cf624f192d8"
        const val DEFAULT_SECRET = "5347be7b22f778a4fb0037ebf8691ee9"
        const val ENDPOINT_LASTFM = "https://ws.audioscrobbler.com/2.0/"
        const val ENDPOINT_LIBREFM = "https://libre.fm/2.0/"
        const val LIBREFM_KEY = "archivetune"
        const val LIBREFM_SECRET = "archivetune"
    }

    var provider: String
        get() = prefs.getString("provider", "lastfm") ?: "lastfm"
        set(value) = prefs.edit().putString("provider", value).apply()

    var apiKey: String
        get() = prefs.getString("api_key", DEFAULT_API_KEY)?.ifBlank { DEFAULT_API_KEY } ?: DEFAULT_API_KEY
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var secret: String
        get() = prefs.getString("secret", DEFAULT_SECRET)?.ifBlank { DEFAULT_SECRET } ?: DEFAULT_SECRET
        set(value) = prefs.edit().putString("secret", value.trim()).apply()

    var sessionKey: String
        get() = prefs.getString("session_key", "") ?: ""
        set(value) = prefs.edit().putString("session_key", value.trim()).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(value) = prefs.edit().putString("username", value.trim()).apply()

    var isScrobbleEnabled: Boolean
        get() = prefs.getBoolean("scrobble_enabled", true)
        set(value) = prefs.edit().putBoolean("scrobble_enabled", value).apply()

    var isNowPlayingEnabled: Boolean
        get() = prefs.getBoolean("now_playing_enabled", true)
        set(value) = prefs.edit().putBoolean("now_playing_enabled", value).apply()

    private var pendingToken: String?
        get() = prefs.getString("pending_token", null)
        set(value) = prefs.edit().putString("pending_token", value).apply()

    fun isConnected(): Boolean {
        return sessionKey.isNotBlank()
    }

    fun disconnect() {
        prefs.edit()
            .remove("session_key")
            .remove("username")
            .remove("pending_token")
            .apply()
        Timber.i("Last.fm disconnected")
    }

    fun saveSession(user: String, sk: String, key: String? = null, sec: String? = null) {
        val editor = prefs.edit()
            .putString("username", user.trim())
            .putString("session_key", sk.trim())
        if (!key.isNullOrBlank()) editor.putString("api_key", key.trim())
        if (!sec.isNullOrBlank()) editor.putString("secret", sec.trim())
        editor.apply()
        Timber.i("Last.fm session saved for user: $user")
    }

    fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun generateApiSig(params: Map<String, String>, secretKey: String): String {
        val sortedKeys = params.keys.filter { it != "format" && it != "api_sig" }.sorted()
        val sb = StringBuilder()
        for (k in sortedKeys) {
            sb.append(k).append(params[k])
        }
        sb.append(secretKey)
        return md5(sb.toString())
    }

    fun getActiveEndpoint(): String =
        if (provider.equals("librefm", ignoreCase = true)) ENDPOINT_LIBREFM else ENDPOINT_LASTFM

    suspend fun loginWithMobileSession(
        user: String,
        pass: String,
        customKey: String? = null,
        customSecret: String? = null,
        isLibreFm: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (isLibreFm) {
                provider = "librefm"
            } else {
                provider = "lastfm"
            }
            val targetEndpoint = getActiveEndpoint()
            val key = if (isLibreFm) {
                customKey?.trim()?.ifBlank { LIBREFM_KEY } ?: LIBREFM_KEY
            } else {
                customKey?.trim()?.ifBlank { apiKey } ?: apiKey
            }
            val sec = if (isLibreFm) {
                customSecret?.trim()?.ifBlank { LIBREFM_SECRET } ?: LIBREFM_SECRET
            } else {
                customSecret?.trim()?.ifBlank { secret } ?: secret
            }

            val params = mutableMapOf(
                "method" to "auth.getMobileSession",
                "username" to user.trim().removePrefix("@"),
                "api_key" to key,
                "format" to "json"
            )

            if (isLibreFm) {
                // Libre.fm uses authToken hash (md5(username.lowercase + md5(password)))
                val innerHash = md5(pass.trim())
                val authToken = md5(user.trim().lowercase() + innerHash)
                params["authToken"] = authToken
            } else {
                params["password"] = pass.trim()
            }

            if (sec.isNotBlank()) {
                params["api_sig"] = generateApiSig(params, sec)
            }

            val formBuilder = FormBody.Builder()
            for ((k, v) in params) {
                formBuilder.add(k, v)
            }

            val request = Request.Builder()
                .url(targetEndpoint)
                .post(formBuilder.build())
                .addHeader("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""
            val json = JSONObject(body)

            if (json.has("error")) {
                val errCode = json.optInt("error")
                val message = json.optString("message", "Error $errCode")
                val detailedMessage = if (errCode == 13) {
                    "Last.fm Error 13 (Invalid signature): Last.fm restricted direct password sessions for this API key. Please authenticate via Web Auth or enter your Session Key in Advanced."
                } else {
                    "${if (isLibreFm) "Libre.fm" else "Last.fm"} error ($errCode): $message"
                }
                return@withContext Result.failure(Exception(detailedMessage))
            }

            val session = json.optJSONObject("session")
            if (session != null && session.has("key")) {
                val sk = session.getString("key")
                val uname = session.optString("name", user)
                saveSession(uname, sk, key, sec)
                return@withContext Result.success(uname)
            }

            Result.failure(Exception("Failed to obtain session key from response"))
        } catch (e: Exception) {
            Timber.e(e, "Error authenticating with scrobbler service")
            Result.failure(e)
        }
    }

    suspend fun startWebAuth(customKey: String? = null, customSecret: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val key = customKey?.trim()?.ifBlank { apiKey } ?: apiKey
                val sec = customSecret?.trim()?.ifBlank { secret } ?: secret

                val params = mutableMapOf(
                    "method" to "auth.getToken",
                    "api_key" to key,
                    "format" to "json"
                )
                if (sec.isNotBlank()) {
                    params["api_sig"] = generateApiSig(params, sec)
                }

                val formBuilder = FormBody.Builder()
                for ((k, v) in params) {
                    formBuilder.add(k, v)
                }

                val request = Request.Builder()
                    .url(ENDPOINT_LASTFM)
                    .post(formBuilder.build())
                    .addHeader("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string() ?: ""
                val json = JSONObject(body)

                if (json.has("error")) {
                    return@withContext Result.failure(Exception(json.optString("message")))
                }

                val token = json.optString("token")
                if (token.isBlank()) {
                    return@withContext Result.failure(Exception("Empty token returned by Last.fm"))
                }

                pendingToken = token
                if (!customKey.isNullOrBlank()) apiKey = customKey
                if (!customSecret.isNullOrBlank()) secret = customSecret

                val authUrl = "https://www.last.fm/api/auth/?api_key=$key&token=$token"
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)

                Result.success(token)
            } catch (e: Exception) {
                Timber.e(e, "Failed to start Last.fm web authorization")
                Result.failure(e)
            }
        }

    suspend fun completeWebAuth(): Result<String> = withContext(Dispatchers.IO) {
        val token = pendingToken
        if (token.isNullOrBlank()) {
            return@withContext Result.failure(Exception("No authorization in progress. Please click 'Authorize in Browser' first."))
        }

        try {
            val params = mutableMapOf(
                "method" to "auth.getSession",
                "token" to token,
                "api_key" to apiKey,
                "format" to "json"
            )
            if (secret.isNotBlank()) {
                params["api_sig"] = generateApiSig(params, secret)
            }

            val formBuilder = FormBody.Builder()
            for ((k, v) in params) {
                formBuilder.add(k, v)
            }

            val request = Request.Builder()
                .url(getActiveEndpoint())
                .post(formBuilder.build())
                .addHeader("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""
            val json = JSONObject(body)

            if (json.has("error")) {
                val errCode = json.optInt("error")
                val msg = json.optString("message")
                if (errCode == 14) {
                    return@withContext Result.failure(Exception("Authorization pending: Please approve access on Last.fm in your browser, then click Complete."))
                }
                return@withContext Result.failure(Exception("Last.fm error ($errCode): $msg"))
            }

            val session = json.optJSONObject("session")
            if (session != null && session.has("key")) {
                val sk = session.getString("key")
                val uname = session.optString("name", "User")
                saveSession(uname, sk)
                pendingToken = null
                return@withContext Result.success(uname)
            }

            Result.failure(Exception("Failed to obtain session key from response"))
        } catch (e: Exception) {
            Timber.e(e, "Error completing Last.fm web auth")
            Result.failure(e)
        }
    }

    suspend fun updateNowPlaying(
        artist: String,
        track: String,
        album: String? = null,
        durationSec: Int? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConnected() || !isNowPlayingEnabled) return@withContext Result.success(Unit)

        try {
            val params = mutableMapOf(
                "method" to "track.updateNowPlaying",
                "artist" to artist,
                "track" to track,
                "api_key" to apiKey,
                "sk" to sessionKey,
                "format" to "json"
            )
            if (!album.isNullOrBlank()) params["album"] = album
            if (durationSec != null && durationSec > 0) params["duration"] = durationSec.toString()

            if (secret.isNotBlank()) {
                params["api_sig"] = generateApiSig(params, secret)
            }

            val formBuilder = FormBody.Builder()
            for ((k, v) in params) {
                formBuilder.add(k, v)
            }

            val request = Request.Builder()
                .url(getActiveEndpoint())
                .post(formBuilder.build())
                .addHeader("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""
            val json = JSONObject(body)
            if (json.has("error")) {
                Timber.w("Last.fm updateNowPlaying error: ${json.optString("message")}")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.w(e, "Last.fm updateNowPlaying network error")
            Result.failure(e)
        }
    }

    suspend fun scrobble(
        artist: String,
        track: String,
        timestampSec: Long,
        album: String? = null,
        durationSec: Int? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!isConnected() || !isScrobbleEnabled) return@withContext Result.success(false)

        try {
            val params = mutableMapOf(
                "method" to "track.scrobble",
                "artist[0]" to artist,
                "track[0]" to track,
                "timestamp[0]" to timestampSec.toString(),
                "api_key" to apiKey,
                "sk" to sessionKey,
                "format" to "json"
            )
            if (!album.isNullOrBlank()) params["album[0]"] = album
            if (durationSec != null && durationSec > 0) params["duration[0]"] = durationSec.toString()

            if (secret.isNotBlank()) {
                params["api_sig"] = generateApiSig(params, secret)
            }

            val formBuilder = FormBody.Builder()
            for ((k, v) in params) {
                formBuilder.add(k, v)
            }

            val request = Request.Builder()
                .url(getActiveEndpoint())
                .post(formBuilder.build())
                .addHeader("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: ""
            val json = JSONObject(body)
            if (json.has("error")) {
                val err = json.optString("message")
                Timber.w("Last.fm scrobble error: $err")
                return@withContext Result.failure(Exception(err))
            }

            Timber.i("Last.fm scrobble successful: $artist - $track")
            Result.success(true)
        } catch (e: Exception) {
            Timber.w(e, "Last.fm scrobble network error")
            Result.failure(e)
        }
    }
}
