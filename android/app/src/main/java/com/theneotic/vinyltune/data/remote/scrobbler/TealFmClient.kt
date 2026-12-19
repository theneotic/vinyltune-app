package com.theneotic.vinyltune.data.remote.scrobbler

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * ATProto / Teal.fm (`fm.teal.alpha.feed.play`) decentralized scrobbling client.
 */
object TealFmClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun submitPlay(
        pdsHost: String,
        accessJwt: String,
        repoDid: String,
        trackName: String,
        artistNames: List<String>,
        releaseName: String? = null,
        durationSeconds: Int? = null,
        musicServiceDomain: String = "music.youtube.com",
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (accessJwt.isBlank() || repoDid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Teal.fm session not configured"))
        }
        runCatching {
            val base = pdsHost.trim().trimEnd('/').ifBlank { "https://bsky.social" }
            val record = JSONObject().apply {
                put("\$type", "fm.teal.alpha.feed.play")
                put("trackName", trackName)
                put("artists", JSONArray().apply {
                    artistNames.forEach { name ->
                        put(JSONObject().put("artistName", name))
                    }
                })
                if (!releaseName.isNullOrBlank()) put("releaseName", releaseName)
                if (durationSeconds != null && durationSeconds > 0) put("duration", durationSeconds)
                put("playedTime", Instant.now().toString())
                put("musicServiceBaseDomain", musicServiceDomain)
                put("submissionClientAgent", "Vinyltune/5.2.0")
            }
            val payload = JSONObject().apply {
                put("repo", repoDid)
                put("collection", "fm.teal.alpha.feed.play")
                put("record", record)
            }
            val req = Request.Builder()
                .url("$base/xrpc/com.atproto.repo.createRecord")
                .header("Authorization", "Bearer $accessJwt")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Timber.w("Teal.fm scrobble HTTP ${resp.code}")
                    false
                } else {
                    true
                }
            }
        }
    }
}
