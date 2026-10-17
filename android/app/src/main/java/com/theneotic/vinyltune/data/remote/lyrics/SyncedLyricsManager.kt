package com.theneotic.vinyltune.data.remote.lyrics

import android.content.Context
import com.theneotic.vinyltune.core.logcat.GlobalLog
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
 * Data model for online lyrics search results.
 */
data class LyricsSearchResult(
    val id: String,
    val trackName: String,
    val artistName: String,
    val albumName: String?,
    val durationSec: Int,
    val isSynced: Boolean,
    val syncedLyrics: String?,
    val plainLyrics: String?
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

    private val lyricsCacheDir = File(context.cacheDir, "vinyltune_lyrics").apply { mkdirs() }

    private val lrcPattern = Pattern.compile("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")

    suspend fun fetchSyncedLines(
        title: String,
        artist: String,
        durationSec: Int = 0
    ): List<LyricsLine> = withContext(Dispatchers.IO) {
        val json = getLyrics(title, artist, durationSec)
        val linesArray = json.optJSONArray("lines")
        val result = mutableListOf<LyricsLine>()
        if (linesArray != null) {
            for (i in 0 until linesArray.length()) {
                val item = linesArray.getJSONObject(i)
                result.add(
                    LyricsLine(
                        startTimeMs = item.optLong("timeMs", 0L),
                        text = item.optString("text", "")
                    )
                )
            }
        }
        if (result.isEmpty()) {
            val plain = json.optString("plain", "")
            if (plain.isNotBlank()) {
                plain.lines().filter { it.isNotBlank() }.forEachIndexed { idx, line ->
                    result.add(LyricsLine(startTimeMs = idx * 3000L, text = line.trim()))
                }
            }
        }
        result
    }

    suspend fun searchOnlineLyrics(query: String): List<LyricsSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val results = mutableListOf<LyricsSearchResult>()
        try {
            val encQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://lrclib.net/api/search?q=$encQuery"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.6.0 (Android; Kotlin)")
                .build()

            val response = httpClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (response.isSuccessful && body.isNotBlank()) {
                val array = JSONArray(body)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val synced = item.optString("syncedLyrics", "")
                    val plain = item.optString("plainLyrics", "")
                    results.add(
                        LyricsSearchResult(
                            id = item.optString("id", i.toString()),
                            trackName = item.optString("trackName", "Unknown"),
                            artistName = item.optString("artistName", "Unknown"),
                            albumName = item.optString("albumName").takeIf { it.isNotBlank() },
                            durationSec = item.optInt("duration", 0),
                            isSynced = synced.isNotBlank(),
                            syncedLyrics = synced.ifBlank { null },
                            plainLyrics = plain.ifBlank { null }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Lyrics search error: ${e.message}")
        }
        results
    }

    private fun cleanSongTitle(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""(?i)\s*[\(\[](?:feat|ft)\.?\s+[^\)\]]+[\)\]]"""), "")
            .replace(Regex("""(?i)\s*[\(\[](?:official\s*(?:video|audio|music\s*video)|lyric\s*video|remaster(?:ed)?|deluxe(?:\s*edition)?)[\)\]]"""), "")
            .replace(Regex("""(?i)\s*-\s*(?:official\s*(?:video|audio)|remaster(?:ed)?)"""), "")
            .trim()
    }

    fun parseLrcLines(rawLrc: String): List<LyricsLine> {
        val result = mutableListOf<LyricsLine>()
        if (rawLrc.isBlank()) return result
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
                result.add(LyricsLine(startTimeMs = timeMs, text = text))
            }
        }
        return result
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        durationSec: Int = 0
    ): JSONObject = withContext(Dispatchers.IO) {
        val cleanTitle = cleanSongTitle(title)
        val cleanArtist = artist.replace(Regex("""(?i)\s*-\s*Topic$"""), "").trim()
        val cacheKey = "${cleanArtist}_${cleanTitle}".replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase()
        val cacheFile = File(lyricsCacheDir, "$cacheKey.json")

        if (cacheFile.exists()) {
            try {
                val cachedContent = cacheFile.readText()
                return@withContext JSONObject(cachedContent)
            } catch (ignored: Exception) {}
        }

        // 1. Direct match on LRCLIB get
        try {
            val encTitle = URLEncoder.encode(cleanTitle, "UTF-8")
            val encArtist = URLEncoder.encode(cleanArtist, "UTF-8")
            val url = "https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist" +
                if (durationSec > 0) "&duration=$durationSec" else ""

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyl/11.6.0 (Android; Kotlin)")
                .build()

            val response = httpClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()

            if (response.isSuccessful && body.isNotBlank()) {
                val json = JSONObject(body)
                val syncedLyricsRaw = json.optString("syncedLyrics", "")
                val plainLyrics = json.optString("plainLyrics", "")

                val parsedLines = parseLrc(syncedLyricsRaw)

                if (parsedLines.length() > 0 || plainLyrics.isNotBlank()) {
                    val result = JSONObject().apply {
                        put("hasSynced", parsedLines.length() > 0)
                        put("plain", plainLyrics)
                        put("lines", parsedLines)
                        put("trackName", json.optString("trackName", title))
                        put("artistName", json.optString("artistName", artist))
                    }

                    cacheFile.writeText(result.toString())
                    GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via direct get: $title ($artist)")
                    return@withContext result
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Direct get failed: ${e.message}")
        }

        // 2. Fallback: Search query with duration matching
        try {
            val searchResults = searchOnlineLyrics("$cleanTitle $cleanArtist")
            val bestCandidate = if (durationSec > 0) {
                searchResults
                    .filter { it.isSynced && it.syncedLyrics != null }
                    .minByOrNull { kotlin.math.abs(it.durationSec - durationSec) }
                    ?: searchResults.firstOrNull { it.isSynced && it.syncedLyrics != null }
                    ?: searchResults.firstOrNull()
            } else {
                searchResults.firstOrNull { it.isSynced && it.syncedLyrics != null } ?: searchResults.firstOrNull()
            }

            if (bestCandidate != null) {
                val syncedRaw = bestCandidate.syncedLyrics.orEmpty()
                val parsedLines = parseLrc(syncedRaw)
                val result = JSONObject().apply {
                    put("hasSynced", parsedLines.length() > 0)
                    put("plain", bestCandidate.plainLyrics.orEmpty())
                    put("lines", parsedLines)
                    put("trackName", bestCandidate.trackName)
                    put("artistName", bestCandidate.artistName)
                }

                cacheFile.writeText(result.toString())
                GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via search fallback: ${bestCandidate.trackName} (${bestCandidate.artistName})")
                return@withContext result
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Lyrics search fallback failed: ${e.message}")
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
