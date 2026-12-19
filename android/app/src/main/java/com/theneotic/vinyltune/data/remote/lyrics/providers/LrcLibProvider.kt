package com.theneotic.vinyltune.data.remote.lyrics.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class LrcLibProvider(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "LrcLib"
    override val displayName = "LrcLib"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")
            val url = "https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist" +
                if (durationSec > 0) "&duration=$durationSec" else ""

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.9.5 (Android; Kotlin)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty body"))

                val json = JSONObject(body)
                val synced = json.optString("syncedLyrics", "")
                val plain = json.optString("plainLyrics", "")
                val lyrics = synced.ifBlank { plain }
                if (lyrics.isNotBlank()) Result.success(lyrics)
                else Result.failure(Exception("No lyrics in response"))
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
            val url = "https://lrclib.net/api/search?q=$encQuery"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.9.5 (Android; Kotlin)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext results
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext results

                val array = JSONArray(body)
                for (i in 0 until array.length().coerceAtMost(10)) {
                    val item = array.getJSONObject(i)
                    val synced = item.optString("syncedLyrics", "")
                    val plain = item.optString("plainLyrics", "")
                    val raw = synced.ifBlank { plain }
                    val cleanLines = raw.lines()
                        .map { it.replace(Regex("""\[\d{2}:\d{2}\.\d{2,3}\]"""), "").trim() }
                        .filter { it.isNotBlank() }
                    val preview = cleanLines.take(6).joinToString("\n")

                    results.add(
                        LyricsSearchResultItem(
                            id = item.optString("id", "lrclib_$i"),
                            providerName = "LrcLib",
                            trackName = item.optString("trackName", "Unknown"),
                            artistName = item.optString("artistName", "Unknown"),
                            albumName = item.optString("albumName").takeIf { it.isNotBlank() },
                            durationSec = item.optInt("duration", 0),
                            isSynced = synced.isNotBlank(),
                            isWordSynced = item.optBoolean("hasWordSync", false),
                            lineCount = cleanLines.size,
                            characterCount = cleanLines.sumOf { it.length },
                            preview = preview,
                            syncedLyrics = synced.ifBlank { null },
                            plainLyrics = plain.ifBlank { null }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // Silently fall back
        }
        results
    }
}
