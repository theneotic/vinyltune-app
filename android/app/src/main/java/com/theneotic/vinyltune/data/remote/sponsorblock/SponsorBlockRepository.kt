package com.theneotic.vinyltune.data.remote.sponsorblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SponsorSegment(
    val category: String,
    val startMs: Long,
    val endMs: Long
)

class SponsorBlockRepository(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun getSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val cleanId = videoId.substringAfterLast("v=").substringBefore("&").trim()
        if (cleanId.isBlank()) return@withContext emptyList()
        cache[cleanId]?.let { return@withContext it }

        try {
            val categoriesJson = "[\"music_offtopic\",\"sponsor\",\"intro\",\"outro\",\"selfpromo\",\"preview\"]"
            val encCategories = URLEncoder.encode(categoriesJson, "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$cleanId&categories=$encCategories"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.6.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()

                val jsonArray = JSONArray(body)
                val segments = mutableListOf<SponsorSegment>()

                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val category = obj.optString("category", "music_offtopic")
                    val segmentPair = obj.optJSONArray("segment")
                    if (segmentPair != null && segmentPair.length() >= 2) {
                        val startSec = segmentPair.getDouble(0)
                        val endSec = segmentPair.getDouble(1)
                        segments.add(
                            SponsorSegment(
                                category = category,
                                startMs = (startSec * 1000).toLong(),
                                endMs = (endSec * 1000).toLong()
                            )
                        )
                    }
                }

                cache[cleanId] = segments
                return@withContext segments
            }
        } catch (e: Exception) {
            Timber.d("SponsorBlock lookup failed or no segments: ${e.message}")
        }
        emptyList()
    }
}
