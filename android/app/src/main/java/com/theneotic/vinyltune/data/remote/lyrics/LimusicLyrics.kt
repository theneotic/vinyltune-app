package com.theneotic.vinyltune.data.remote.lyrics

import com.theneotic.vinyltune.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * OkHttp-backed (pooled HTTP/2) client for Limusic's word/line-synced lyrics API
 * (`https://lyrics.limusic.app/v1/lyrics/{videoId}`).
 */
object LimusicLyrics {
    private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
    private val client = Http.client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(videoId: String): List<LyricsLine>? = withContext(Dispatchers.IO) {
        if (!videoIdPattern.matches(videoId)) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("https://lyrics.limusic.app/v1/lyrics/$videoId")
                .header("User-Agent", "VinylTune/5.2.0 (https://github.com/theneotic/vinyltune-app)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return@withContext null
                val json = JSONObject(body)
                if (json.optBoolean("instrumental", false)) return@withContext null
                val linesArr = json.optJSONArray("lines") ?: return@withContext null
                val out = mutableListOf<LyricsLine>()
                for (i in 0 until linesArr.length()) {
                    val obj = linesArr.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    var startMs = obj.optLong("start", -1L)
                    if (startMs < 0L) {
                        val words = obj.optJSONArray("words")
                        if (words != null && words.length() > 0) {
                            startMs = words.optJSONObject(0)?.optLong("start", 0L) ?: 0L
                        } else {
                            startMs = 0L
                        }
                    }
                    val translation = obj.optString("translation", "").takeIf { it.isNotBlank() }
                    val roman = obj.optString("romanization", "").takeIf { it.isNotBlank() }
                    out.add(LyricsLine(startTimeMs = startMs.coerceAtLeast(0L), text = text, translation = translation, romanization = roman))
                }
                out.takeIf { it.isNotEmpty() }?.sortedBy { it.startTimeMs }
            }
        }.getOrNull()
    }
}
