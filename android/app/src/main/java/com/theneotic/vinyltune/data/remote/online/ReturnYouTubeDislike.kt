package com.theneotic.vinyltune.data.remote.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class VideoVoteStats(
    val videoId: String,
    val likes: Long,
    val dislikes: Long,
    val rating: Double,
    val viewCount: Long,
)

/**
 * Fetches community engagement and dislike telemetry via the ReturnYouTubeDislike API.
 */
object ReturnYouTubeDislike {
    private val cache = ConcurrentHashMap<String, VideoVoteStats>()
    private val client = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun fetchVotes(videoId: String): VideoVoteStats? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        cache[videoId]?.let { return@withContext it }
        runCatching {
            val req = Request.Builder()
                .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                val json = JSONObject(body)
                val stats = VideoVoteStats(
                    videoId = videoId,
                    likes = json.optLong("likes", 0L),
                    dislikes = json.optLong("dislikes", 0L),
                    rating = json.optDouble("rating", 0.0),
                    viewCount = json.optLong("viewCount", 0L),
                )
                cache[videoId] = stats
                stats
            }
        }.onFailure {
            Timber.d("RYD lookup skipped for $videoId: ${it.message}")
        }.getOrNull()
    }
}
