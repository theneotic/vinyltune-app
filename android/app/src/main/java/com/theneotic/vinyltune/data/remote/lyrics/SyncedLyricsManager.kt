package com.theneotic.vinyltune.data.remote.lyrics

import android.content.Context
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.data.remote.lyrics.providers.LyricsProviderRegistry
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
 * Data model for online lyrics search results with multi-provider metadata matching ArchiveTune.
 */
data class LyricsSearchResult(
    val id: String,
    val providerName: String = "LrcLib",
    val trackName: String,
    val artistName: String,
    val albumName: String? = null,
    val durationSec: Int = 0,
    val isSynced: Boolean = false,
    val isLineSynced: Boolean = false,
    val isWordSynced: Boolean = false,
    val lineCount: Int = 0,
    val characterCount: Int = 0,
    val preview: String = "",
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
)

/**
 * SyncedLyricsManager retrieves, parses, and provides synchronized LRC lyrics
 * across 11 ArchiveTune providers with millimeter-level timestamps for live playback display.
 */
class SyncedLyricsManager(private val context: Context) {

    private val httpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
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
            // Search across active providers from registry
            val providerResults = LyricsProviderRegistry.searchAcrossProviders(context, query)
            for (item in providerResults) {
                results.add(
                    LyricsSearchResult(
                        id = item.id,
                        providerName = item.providerName,
                        trackName = item.trackName,
                        artistName = item.artistName,
                        albumName = item.albumName,
                        durationSec = item.durationSec,
                        isSynced = item.isSynced,
                        isLineSynced = item.isSynced,
                        isWordSynced = item.isWordSynced,
                        lineCount = item.lineCount,
                        characterCount = item.characterCount,
                        preview = item.preview,
                        syncedLyrics = item.syncedLyrics,
                        plainLyrics = item.plainLyrics
                    )
                )
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Multi-provider lyrics search error: ${e.message}")
        }

        // Direct fallback on LrcLib if empty
        if (results.isEmpty()) {
            try {
                val encQuery = URLEncoder.encode(query.trim(), "UTF-8")
                val url = "https://lrclib.net/api/search?q=$encQuery"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Vinyltune/11.9.5 (Android; Kotlin)")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful && body.isNotBlank()) {
                        val array = JSONArray(body)
                        for (i in 0 until array.length().coerceAtMost(10)) {
                            val item = array.getJSONObject(i)
                            val synced = item.optString("syncedLyrics", "")
                            val plain = item.optString("plainLyrics", "")
                            val hasWordSync = item.optBoolean("hasWordSync", false)
                            val rawText = synced.ifBlank { plain }
                            val cleanLines = rawText.lines()
                                .map { it.replace(Regex("""\[\d{2}:\d{2}\.\d{2,3}\]"""), "").trim() }
                                .filter { it.isNotBlank() }
                            val preview = cleanLines.take(8).joinToString("\n")

                            results.add(
                                LyricsSearchResult(
                                    id = item.optString("id", i.toString()),
                                    providerName = if (hasWordSync) "BetterLyrics" else "LrcLib",
                                    trackName = item.optString("trackName", item.optString("name", "Unknown")),
                                    artistName = item.optString("artistName", "Unknown"),
                                    albumName = item.optString("albumName").takeIf { it.isNotBlank() },
                                    durationSec = item.optInt("duration", 0),
                                    isSynced = synced.isNotBlank(),
                                    isLineSynced = synced.isNotBlank(),
                                    isWordSynced = hasWordSync,
                                    lineCount = cleanLines.size,
                                    characterCount = cleanLines.sumOf { it.length },
                                preview = preview,
                                syncedLyrics = synced.ifBlank { null },
                                plainLyrics = plain.ifBlank { null }
                            )
                        )
                    }
                }
                }
            } catch (e: Exception) {
                GlobalLog.append(android.util.Log.WARN, "Lyrics", "LrcLib fallback error: ${e.message}")
            }
        }
        results.filter { isProviderEnabled(it.providerName) }
    }

    /** Checks Appearance Studio › Features provider toggles (all allowed if unset). */
    fun isProviderEnabled(providerName: String): Boolean {
        val raw = context.getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE)
            .getString("enabled_lyrics_providers", null)
        if (raw.isNullOrBlank()) return true
        val normalized = providerName.uppercase().replace(" ", "_").replace("-", "_")
        val enabled = raw.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
        return enabled.isEmpty() || enabled.any { key -> normalized.contains(key) || key.contains(normalized) }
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
        val trimmed = rawLrc.trim()
        if (MlxFormat.isMlxFormat(trimmed)) {
            val parsedMlx = MlxFormat.parse(trimmed).toLyricsLines()
            if (parsedMlx.isNotEmpty()) return parsedMlx
        }
        if (trimmed.startsWith("<") && (trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("http://www.w3.org/ns/ttml", ignoreCase = true))) {
            val parsed = TTMLParser.parseTTML(trimmed)
            if (parsed.isNotEmpty()) {
                return parsed.map { line ->
                    LyricsLine(
                        startTimeMs = (line.startTime * 1000).toLong(),
                        text = line.text
                    )
                }
            }
        }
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
                // Self-heal poisoned cache entries written before placeholder filtering.
                if (cachedContent.contains("NO LYRICS FOUND", ignoreCase = true)) {
                    cacheFile.delete()
                } else {
                    return@withContext JSONObject(cachedContent)
                }
            } catch (ignored: Exception) {
                runCatching { cacheFile.delete() }
            }
        }

        // 0. Installed .vinyl / .arch Module lyrics providers (highest priority when enabled)
        if (isProviderEnabled("MODULE")) {
            runCatching {
                com.theneotic.vinyltune.data.remote.lyrics.providers.ModuleLyricsProvider.fetch(
                    context = context,
                    title = cleanTitle,
                    artist = cleanArtist,
                    durationSec = durationSec,
                )
            }.getOrNull()?.let { mod ->
                val arr = JSONArray()
                parseLrcLines(mod.syncedLyrics.orEmpty()).forEach { ln ->
                    arr.put(JSONObject().put("timeMs", ln.startTimeMs).put("text", ln.text))
                }
                return@withContext JSONObject()
                    .put("hasSynced", arr.length() > 0)
                    .put("plain", mod.plainLyrics.orEmpty())
                    .put("lines", arr)
                    .put("trackName", mod.trackName)
                    .put("artistName", mod.artistName)
                    .put("provider", mod.providerName)
            }
        }

        // 1. Preferred Multi-Provider Query (ArchiveTune Registry)
        try {
            val providerMatch = LyricsProviderRegistry.fetchFirstAvailableLyrics(
                context = context,
                title = cleanTitle,
                artist = cleanArtist,
                album = null,
                durationSec = durationSec
            )

            if (providerMatch != null) {
                val (providerName, rawLyrics) = providerMatch
                val parsed = parseLrcLines(rawLyrics)
                val parsedLines = JSONArray().apply {
                    parsed.forEach { ln ->
                        put(JSONObject().put("timeMs", ln.startTimeMs).put("text", ln.text))
                    }
                }

                val result = JSONObject().apply {
                    put("hasSynced", parsedLines.length() > 0)
                    put("plain", if (parsedLines.length() == 0) rawLyrics else "")
                    put("lines", parsedLines)
                    put("trackName", title)
                    put("artistName", artist)
                    put("provider", providerName)
                }

                if (parsedLines.length() > 0 || rawLyrics.isNotBlank()) {
                    cacheFile.writeText(result.toString())
                }
                GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched lyrics from $providerName for: $title ($artist)")
                return@withContext result
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Provider registry lookup error: ${e.message}")
        }

        // 2. Direct match on LRCLIB get as reliable fallback
        try {
            val encTitle = URLEncoder.encode(cleanTitle, "UTF-8")
            val encArtist = URLEncoder.encode(cleanArtist, "UTF-8")
            val url = "https://lrclib.net/api/get?track_name=$encTitle&artist_name=$encArtist" +
                if (durationSec > 0) "&duration=$durationSec" else ""

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vinyltune/11.9.5 (Android; Kotlin)")
                .build()

            httpClient.newCall(request).execute().use { response ->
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
                            put("provider", "LrcLib")
                        }

                        cacheFile.writeText(result.toString())
                        GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via LrcLib: $title ($artist)")
                        return@withContext result
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "LrcLib direct get failed: ${e.message}")
        }

        // 3. Fallback: Search online with duration matching
        try {
            val searchResults = searchOnlineLyrics("$cleanTitle $cleanArtist")
                .filterNot { it.trackName.contains("NO LYRICS FOUND", ignoreCase = true) }
            val bestCandidate = if (durationSec > 0) {
                searchResults
                    .filter { it.isSynced && !it.syncedLyrics.isNullOrBlank() }
                    .minByOrNull { kotlin.math.abs(it.durationSec - durationSec) }
                    ?: searchResults.firstOrNull { it.isSynced && !it.syncedLyrics.isNullOrBlank() }
                    ?: searchResults.firstOrNull { !it.plainLyrics.isNullOrBlank() }
            } else {
                searchResults.firstOrNull { it.isSynced && !it.syncedLyrics.isNullOrBlank() }
                    ?: searchResults.firstOrNull { !it.plainLyrics.isNullOrBlank() }
            }

            if (bestCandidate != null) {
                val syncedRaw = bestCandidate.syncedLyrics.orEmpty()
                val parsedLines = JSONArray().apply {
                    parseLrcLines(syncedRaw).forEach { ln ->
                        put(JSONObject().put("timeMs", ln.startTimeMs).put("text", ln.text))
                    }
                }
                val result = JSONObject().apply {
                    put("hasSynced", parsedLines.length() > 0)
                    put("plain", bestCandidate.plainLyrics.orEmpty())
                    put("lines", parsedLines)
                    put("trackName", bestCandidate.trackName)
                    put("artistName", bestCandidate.artistName)
                    put("provider", bestCandidate.providerName)
                }

                if (parsedLines.length() > 0 || !bestCandidate.plainLyrics.isNullOrBlank()) {
                    cacheFile.writeText(result.toString())
                }
                GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via fallback: ${bestCandidate.trackName}")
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
