package com.theneotic.vinyltune.data.remote.lyrics.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class BetterLyricsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "BetterLyrics"
    override val displayName = "BetterLyrics"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")
            val url = "https://lyrics-api.boidu.dev/getLyrics?s=$encTitle&a=$encArtist" +
                (if (durationSec > 0) "&d=$durationSec" else "")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ArchiveTune/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty body"))

                val lrcText = extractLyricsContent(body)
                if (lrcText.isNotBlank()) Result.success(lrcText)
                else Result.failure(Exception("No lyrics in payload"))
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
            val url = "https://lyrics-api.boidu.dev/getLyrics?s=$encQuery"
            val request = Request.Builder().url(url).header("User-Agent", "ArchiveTune/1.0").build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext results
                val body = response.body?.string().orEmpty()
                val lrcText = extractLyricsContent(body)
                if (lrcText.isNotBlank()) {
                    val cleanLines = lrcText.lines().filter { it.isNotBlank() }
                    results.add(
                        LyricsSearchResultItem(
                            id = "betterlyrics_0",
                            providerName = "BetterLyrics",
                            trackName = query,
                            artistName = "BetterLyrics Provider",
                            isSynced = true,
                            isWordSynced = true,
                            lineCount = cleanLines.size,
                            characterCount = cleanLines.sumOf { it.length },
                            preview = cleanLines.take(6).joinToString("\n"),
                            syncedLyrics = lrcText
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        results
    }

    private fun extractLyricsContent(raw: String): String {
        return try {
            val json = JSONObject(raw)
            json.optString("lyrics", json.optString("content", json.optString("lrc", raw)))
        } catch (_: Exception) {
            raw
        }
    }
}

class BetterLyricsPortatoProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    override val name = "BetterLyrics Portato"
    override val displayName = "BetterLyrics Portato"

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")
            val url = "https://lyrics-api.boidu.dev/qq/getLyrics?s=$encTitle&a=$encArtist" +
                (if (durationSec > 0) "&d=$durationSec" else "")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ArchiveTune/1.0 (Android)")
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
                else Result.failure(Exception("No lyrics in payload"))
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
            val url = "https://lyrics-api.boidu.dev/qq/getLyrics?s=$encQuery"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ArchiveTune/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext results
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext results

                val lrcText = try {
                    val json = JSONObject(body)
                    json.optString("lyrics", json.optString("content", body))
                } catch (_: Exception) {
                    body
                }

                if (lrcText.isNotBlank()) {
                    val cleanLines = lrcText.lines()
                        .map { it.replace(Regex("""\[\d{2}:\d{2}\.\d{2,3}\]"""), "").trim() }
                        .filter { it.isNotBlank() }
                    val preview = cleanLines.take(6).joinToString("\n")

                    results.add(
                        LyricsSearchResultItem(
                            id = "portato_0",
                            providerName = name,
                            trackName = query,
                            artistName = "BetterLyrics Portato",
                            albumName = null,
                            durationSec = 0,
                            isSynced = lrcText.contains(Regex("""\[\d{2}:\d{2}""")),
                            isWordSynced = true,
                            lineCount = cleanLines.size,
                            characterCount = cleanLines.sumOf { it.length },
                            preview = preview,
                            syncedLyrics = if (lrcText.contains(Regex("""\[\d{2}:\d{2}"""))) lrcText else null,
                            plainLyrics = if (!lrcText.contains(Regex("""\[\d{2}:\d{2}"""))) lrcText else null
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        results
    }
}
