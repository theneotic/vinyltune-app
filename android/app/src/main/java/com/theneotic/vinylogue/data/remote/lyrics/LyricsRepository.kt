package com.theneotic.vinylogue.data.remote.lyrics

import com.theneotic.vinylogue.domain.model.LyricLine
import com.theneotic.vinylogue.domain.model.Lyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class SyncedLine(val text: String, val startMs: Long, val translation: String? = null)

class LyricsRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val lrcRegex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")

    suspend fun fetchLyrics(title: String, artist: String): Lyrics = withContext(Dispatchers.IO) {
        // 1. Try LrcLib first
        val lrcLibResult = fetchFromLrcLib(title, artist)
        if (lrcLibResult != null && lrcLibResult.lines.isNotEmpty()) {
            return@withContext lrcLibResult
        }

        // 2. Try KuGou Fallback
        val kuGouResult = fetchFromKuGou(title, artist)
        if (kuGouResult != null && kuGouResult.lines.isNotEmpty()) {
            return@withContext kuGouResult
        }

        Lyrics(trackId = "$title-$artist", isSynced = false, lines = emptyList(), source = "None")
    }

    private fun fetchFromLrcLib(title: String, artist: String): Lyrics? {
        try {
            val encTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encArtist = URLEncoder.encode(artist.trim(), "UTF-8")
            val request = Request.Builder()
                .url("https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist")
                .header("User-Agent", "Vinyltune/11.6.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val syncedLyrics = json.optString("syncedLyrics", "")
                if (syncedLyrics.isNotBlank()) {
                    val lines = parseLrcString(syncedLyrics)
                    return Lyrics(
                        trackId = "$title-$artist",
                        isSynced = true,
                        lines = lines,
                        source = "LrcLib"
                    )
                }
                val plainLyrics = json.optString("plainLyrics", "")
                if (plainLyrics.isNotBlank()) {
                    val lines = plainLyrics.lines().filter { it.isNotBlank() }.mapIndexed { idx, line ->
                        LyricLine(startMs = idx * 3000L, text = line.trim())
                    }
                    return Lyrics(
                        trackId = "$title-$artist",
                        isSynced = false,
                        lines = lines,
                        source = "LrcLib Plain"
                    )
                }
            }
        } catch (e: Exception) {
            Timber.d("LrcLib fetch error: ${e.message}")
        }
        return null
    }

    private fun fetchFromKuGou(title: String, artist: String): Lyrics? {
        try {
            val encQuery = URLEncoder.encode("$artist $title", "UTF-8")
            val searchReq = Request.Builder()
                .url("http://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$encQuery&duration=0&hash=")
                .header("User-Agent", "Vinyltune/11.6.0")
                .build()

            client.newCall(searchReq).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val first = candidates.getJSONObject(0)
                    val id = first.optString("id")
                    val accessKey = first.optString("accesskey")

                    val dlReq = Request.Builder()
                        .url("http://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8")
                        .build()

                    client.newCall(dlReq).execute().use { dlResp ->
                        if (!dlResp.isSuccessful) return null
                        val dlBody = dlResp.body?.string().orEmpty()
                        if (dlBody.isNotBlank()) {
                            val dlJson = JSONObject(dlBody)
                            val base64Content = dlJson.optString("content", "")
                            if (base64Content.isNotBlank()) {
                                val decodedLrc = String(android.util.Base64.decode(base64Content, android.util.Base64.DEFAULT), Charsets.UTF_8)
                                val lines = parseLrcString(decodedLrc)
                                return Lyrics(
                                    trackId = "$title-$artist",
                                    isSynced = true,
                                    lines = lines,
                                    source = "KuGou"
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.d("KuGou fetch error: ${e.message}")
        }
        return null
    }

    fun parseLrcString(lrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        lrc.lines().forEach { line ->
            val match = lrcRegex.find(line)
            if (match != null) {
                val min = match.groupValues[1].toLong()
                val sec = match.groupValues[2].toLong()
                val msPart = match.groupValues[3]
                val ms = if (msPart.length == 2) msPart.toLong() * 10 else msPart.toLong()
                val timestamp = min * 60000 + sec * 1000 + ms
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(startMs = timestamp, text = text))
                }
            }
        }
        return lines.sortedBy { it.startMs }
    }
}
