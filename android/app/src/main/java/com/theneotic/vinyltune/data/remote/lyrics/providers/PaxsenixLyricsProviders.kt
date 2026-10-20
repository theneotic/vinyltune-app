package com.theneotic.vinyltune.data.remote.lyrics.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

abstract class BasePaxsenixProvider(
    private val endpointPath: String,
    override val name: String,
    override val displayName: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) : LyricsProvider {

    var apiKey: String = ""

    override suspend fun getLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")
            val url = "https://api.paxsenix.org/$endpointPath?title=$encTitle&artist=$encArtist"

            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "ArchiveTune/1.0")
                .header("Accept", "application/json, text/plain, */*")

            if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("HTTP ${response.code}"))
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty body"))

                val lrcText = try {
                    val json = JSONObject(body)
                    json.optString("lyrics", json.optString("syncedLyrics", json.optString("plainLyrics", body)))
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

    override suspend fun searchLyrics(query: String): List<LyricsSearchResultItem> = emptyList()
}

class PaxsenixAppleMusicLyricsProvider : BasePaxsenixProvider(
    endpointPath = "lyrics/apple-music",
    name = "Paxsenix: Apple Music",
    displayName = "Paxsenix: Apple Music"
)

class PaxsenixSpotifyLyricsProvider : BasePaxsenixProvider(
    endpointPath = "lyrics/spotify",
    name = "Paxsenix: Spotify",
    displayName = "Paxsenix: Spotify"
)

class PaxsenixMusixmatchLyricsProvider : BasePaxsenixProvider(
    endpointPath = "lyrics/musixmatch",
    name = "Paxsenix: Musixmatch",
    displayName = "Paxsenix: Musixmatch"
)
