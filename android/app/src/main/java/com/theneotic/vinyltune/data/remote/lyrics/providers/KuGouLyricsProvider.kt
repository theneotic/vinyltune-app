package com.theneotic.vinyltune.data.remote.lyrics.providers

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class KuGouLyricsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "KuGou"
    override val displayName = "KuGou"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val query = "$artist - $title"
            val encQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val durationParam = if (durationSec > 0) "&duration=${durationSec * 1000}" else ""
            val searchUrl = "http://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$encQuery$durationParam&hash="

            val request = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "KuGou2012-7063-kugou_service")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates") ?: return@withContext Result.failure(Exception("No candidates"))
                if (candidates.length() == 0) return@withContext Result.failure(Exception("Zero candidates"))

                val first = candidates.getJSONObject(0)
                val id = first.optString("id")
                val accessKey = first.optString("accesskey")

                val downloadUrl = "http://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8"
                val dlRequest = Request.Builder().url(downloadUrl).build()

                client.newCall(dlRequest).execute().use { dlResponse ->
                    if (!dlResponse.isSuccessful) return@withContext Result.failure(Exception("Download failed"))
                    val dlBody = dlResponse.body?.string().orEmpty()
                    val dlJson = JSONObject(dlBody)
                    val base64Content = dlJson.optString("content", "")
                    if (base64Content.isBlank()) return@withContext Result.failure(Exception("Empty content"))

                    val decodedBytes = Base64.decode(base64Content, Base64.DEFAULT)
                    val lrcText = String(decodedBytes, Charsets.UTF_8)
                    Result.success(lrcText)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<LyricsSearchResultItem>()
        if (query.isBlank()) return@withContext results
        try {
            val encQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val searchUrl = "http://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$encQuery&hash="

            val request = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "KuGou2012-7063-kugou_service")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext results
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates") ?: return@withContext results

                for (i in 0 until candidates.length().coerceAtMost(8)) {
                    val item = candidates.getJSONObject(i)
                    val id = item.optString("id")
                    val accessKey = item.optString("accesskey")
                    val songName = item.optString("song", "Unknown")
                    val singer = item.optString("singer", "Unknown")
                    val durSec = item.optInt("duration", 0) / 1000

                    results.add(
                        LyricsSearchResultItem(
                            id = "kugou_${id}_${accessKey}",
                            providerName = "KuGou",
                            trackName = songName,
                            artistName = singer,
                            albumName = null,
                            durationSec = durSec,
                            isSynced = true,
                            isWordSynced = false,
                            preview = "$songName - $singer (KuGou)",
                            syncedLyrics = null
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        results
    }
}
