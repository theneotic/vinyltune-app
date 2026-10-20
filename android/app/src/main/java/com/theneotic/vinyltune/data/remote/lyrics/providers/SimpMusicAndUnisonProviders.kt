package com.theneotic.vinyltune.data.remote.lyrics.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SimpMusicLyricsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "SimpMusic"
    override val displayName = "SimpMusic"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encQuery = URLEncoder.encode("$artist $title", "UTF-8")
            val url = "https://api-lyrics.simpmusic.org/v1/?query=$encQuery"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "SimpMusicLyrics/1.0")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty body"))

                val json = JSONObject(body)
                val synced = json.optString("syncedLyrics", json.optString("lyrics", ""))
                if (synced.isNotBlank()) Result.success(synced)
                else Result.failure(Exception("No lyrics in SimpMusic payload"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = emptyList()
}

class UnisonLyricsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "Unison"
    override val displayName = "Unison"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encQuery = URLEncoder.encode("$artist $title", "UTF-8")
            val url = "https://unison.boidu.dev/search?q=$encQuery"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ArchiveTune")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty body"))

                val lrcText = try {
                    val json = JSONObject(body)
                    json.optString("lyrics", json.optString("content", body))
                } catch (_: Exception) {
                    body
                }
                if (lrcText.isNotBlank()) Result.success(lrcText)
                else Result.failure(Exception("No lyrics in Unison payload"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = emptyList()
}

class MegalobizLyricsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) : LyricsProvider {

    override val name = "Megalobiz"
    override val displayName = "Megalobiz"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val query = "$artist $title".trim()
            val encQuery = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://www.megalobiz.com/searchall?qry=$encQuery"

            val request = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val html = response.body?.string().orEmpty()
                val match = Regex("""<span id="lrc_[\d]+_details">([\s\S]*?)</span>""").find(html)
                val lrcContent = match?.groupValues?.getOrNull(1)?.replace("&amp;", "&")?.trim()
                if (!lrcContent.isNullOrBlank()) Result.success(lrcContent)
                else Result.failure(Exception("Lyrics not found on Megalobiz"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = emptyList()
}
