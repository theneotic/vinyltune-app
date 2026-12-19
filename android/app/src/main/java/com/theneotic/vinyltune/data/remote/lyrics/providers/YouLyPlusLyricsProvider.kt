package com.theneotic.vinyltune.data.remote.lyrics.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class YouLyPlusLyricsProvider(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "YouLyPlus"
    override val displayName = "YouLyPlus"

    private val mirrors = listOf(
        "https://lyricsplus.binimum.org/",
        "https://lyricsplus.prjktla.my.id/",
        "https://lyricsplus.atomix.one/"
    )

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
        val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")

        for (base in mirrors) {
            try {
                val url = "${base}v2/lyrics/get?title=$encTitle&artist=$encArtist"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "VinylTune")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use

                    val parsed = parseYouLyPlusBody(body)
                    if (parsed.isNotBlank()) return@withContext Result.success(parsed)
                }
            } catch (_: Exception) {}
        }
        Result.failure(Exception("YouLyPlus lyrics unavailable"))
    }

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<LyricsSearchResultItem>()
        if (query.isBlank()) return@withContext results
        val encQuery = URLEncoder.encode(query.trim(), "UTF-8")

        for (base in mirrors) {
            try {
                val url = "${base}v2/lyrics/get?title=$encQuery"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Vinyltune/12.0.0 (Android)")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use

                    val parsed = parseYouLyPlusBody(body)
                    if (parsed.isNotBlank()) {
                        val cleanLines = parsed.lines()
                            .map { it.replace(Regex("""\[\d{2}:\d{2}\.\d{2,3}\]"""), "").trim() }
                            .filter { it.isNotBlank() }
                        val preview = cleanLines.take(6).joinToString("\n")
                        val isSynced = parsed.contains(Regex("""\[\d{2}:\d{2}"""))

                        results.add(
                            LyricsSearchResultItem(
                                id = "youlyplus_${System.currentTimeMillis()}",
                                providerName = name,
                                trackName = query,
                                artistName = "YouLyPlus",
                                albumName = null,
                                durationSec = 0,
                                isSynced = isSynced,
                                isWordSynced = false,
                                lineCount = cleanLines.size,
                                characterCount = cleanLines.sumOf { it.length },
                                preview = preview,
                                syncedLyrics = if (isSynced) parsed else null,
                                plainLyrics = if (!isSynced) parsed else null
                            )
                        )
                        return@withContext results
                    }
                }
            } catch (_: Exception) {}
        }
        results
    }

    private fun parseYouLyPlusBody(body: String): String {
        return try {
            val json = JSONObject(body)
            if (json.has("lyrics")) {
                val lyricsObj = json.get("lyrics")
                if (lyricsObj is JSONArray) {
                    val sb = StringBuilder()
                    for (i in 0 until lyricsObj.length()) {
                        val item = lyricsObj.getJSONObject(i)
                        val timeMs = item.optLong("time", 0L)
                        val text = item.optString("text", "")
                        val min = (timeMs / 1000) / 60
                        val sec = (timeMs / 1000) % 60
                        val ms = (timeMs % 1000) / 10
                        sb.append(String.format("[%02d:%02d.%02d]%s\n", min, sec, ms, text))
                    }
                    return sb.toString().trim()
                } else if (lyricsObj is String) {
                    return lyricsObj
                }
            }
            if (json.has("syncedLyrics")) return json.optString("syncedLyrics")
            if (json.has("plainLyrics")) return json.optString("plainLyrics")
            body
        } catch (_: Exception) {
            body
        }
    }
}
