package com.theneotic.vinylogue.data.remote.lyrics

import android.content.Context
import com.theneotic.vinylogue.core.logcat.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Data model for a synchronized lyrics line with timestamp and translation.
 */
data class LyricsLine(
    val startTimeMs: Long,
    val text: String,
    val translation: String? = null,
    val romanization: String? = null
)

/**
 * SyncedLyricsManager retrieves, parses, and provides synchronized LRC lyrics
 * with millimeter-level timestamps for live synchronized playback display.
 */
class SyncedLyricsManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val lyricsCacheDir = File(context.cacheDir, "vinylogue_lyrics").apply { mkdirs() }

    private val lrcPattern = Pattern.compile("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")

    suspend fun getLyrics(
        title: String,
        artist: String,
        durationSec: Int = 0
    ): JSONObject = withContext(Dispatchers.IO) {
        val cacheKey = "${artist}_${title}".replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase()
        val cacheFile = File(lyricsCacheDir, "$cacheKey.json")

        if (cacheFile.exists()) {
            try {
                val cachedContent = cacheFile.readText()
                return@withContext JSONObject(cachedContent)
            } catch (ignored: Exception) {}
        }

        try {
            val encTitle = URLEncoder.encode(title, "UTF-8")
            val encArtist = URLEncoder.encode(artist, "UTF-8")
            val url = "https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist" +
                if (durationSec > 0) "&duration=$durationSec" else ""

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinylogue/2.4 (Android; Kotlin)")
                .build()

            val response = httpClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()

            if (response.isSuccessful && body.isNotBlank()) {
                val json = JSONObject(body)
                val syncedLyricsRaw = json.optString("syncedLyrics", "")
                val plainLyrics = json.optString("plainLyrics", "")

                val parsedLines = parseLrc(syncedLyricsRaw)

                val result = JSONObject().apply {
                    put("hasSynced", parsedLines.length() > 0)
                    put("plain", plainLyrics)
                    put("lines", parsedLines)
                    put("trackName", json.optString("trackName", title))
                    put("artistName", json.optString("artistName", artist))
                }

                cacheFile.writeText(result.toString())
                GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics for: $title ($artist)")
                return@withContext result
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Synced lyrics fetch error: ${e.message}")
        }

        JSONObject().apply {
            put("hasSynced", false)
            put("plain", "")
            put("lines", JSONArray())
        }
    }

    private fun parseLrc(rawLrc: String): JSONArray {
        val array = JSONArray()
        if (rawLrc.isBlank()) return array

        val lines = rawLrc.lines()
        for (line in lines) {
            val matcher = lrcPattern.matcher(line.trim())
            if (matcher.matches()) {
                val minutes = matcher.group(1)?.toLongOrNull() ?: 0L
                val seconds = matcher.group(2)?.toLongOrNull() ?: 0L
                val millisRaw = matcher.group(3) ?: "0"
                val millis = if (millisRaw.length == 2) millisRaw.toLong() * 10 else millisRaw.toLong()
                val text = matcher.group(4)?.trim().orEmpty()

                val timeMs = (minutes * 60 + seconds) * 1000 + millis

                val item = JSONObject().apply {
                    put("timeMs", timeMs)
                    put("text", text)
                }
                array.put(item)
            }
        }
        return array
    }
}
