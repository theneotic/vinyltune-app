package com.theneotic.vinyltune.data.remote.canvas

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CanvasArtwork(
    val videoUrl: String,
    val durationMs: Long? = null,
    val source: String = "Spotify"
)

class CanvasArtworkRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val memoryCache = ConcurrentHashMap<String, CanvasArtwork>()

    suspend fun resolveCanvas(title: String, artist: String): CanvasArtwork? = withContext(Dispatchers.IO) {
        val cacheKey = "${artist}_${title}".lowercase()
        memoryCache[cacheKey]?.let { return@withContext it }

        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")

            // Query public Canvas mirror API
            val request = Request.Builder()
                .url("https://canvas.koiverse.org/api/canvas?title=$encTitle&artist=$encArtist")
                .header("User-Agent", "Vinyltune/11.6.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val videoUrl = json.optString("canvas_url", "").ifEmpty { json.optString("url", "") }
                        if (videoUrl.isNotBlank()) {
                            val artwork = CanvasArtwork(
                                videoUrl = videoUrl,
                                durationMs = json.optLong("duration_ms", 8000L),
                                source = json.optString("source", "Canvas")
                            )
                            memoryCache[cacheKey] = artwork
                            return@withContext artwork
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.d("Canvas lookup unavailable: ${e.message}")
        }
        null
    }
}
