package com.theneotic.vinyltune.data.remote.lyrics

import android.content.Context
import com.theneotic.vinyltune.core.logcat.GlobalLog
import com.theneotic.vinyltune.data.remote.lyrics.providers.LyricsProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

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
 * Data model for online lyrics search results with multi-provider metadata.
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
 * SyncedLyricsManager retrieves, parses, and provides synchronized lyrics
 * across local modules and online providers with clamped timestamps for live playback.
 */
class SyncedLyricsManager(private val context: Context) {

    private val httpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private val lyricsCacheDir = File(context.cacheDir, "vinyltune_lyrics").apply { mkdirs() }

    private val lrcTimestampTokenRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,4}))?\]""")
    private val inlineWordTagRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,4})?>""")

    private companion object {
        const val MAX_TIMESTAMP_MS = 24L * 60L * 60L * 1000L
        const val PLAIN_LINE_STEP_MS = 3_000L
        const val USER_AGENT = "Vinyltune/11.9.5 (Android; Kotlin)"
    }

    private fun clampTimeMs(timeMs: Long): Long = timeMs.coerceIn(0L, MAX_TIMESTAMP_MS)

    private fun secondsToClampedMs(seconds: Double): Long {
        if (!seconds.isFinite()) return 0L
        return clampTimeMs((seconds * 1000.0).toLong())
    }

    private fun isPlaceholderText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        if (looksLikeHtml(trimmed)) return true
        val lower = trimmed.lowercase()
        if (lower.contains("no lyrics found")) return true
        return lower == "lyrics not available" ||
            lower == "no lyrics available" ||
            lower == "not found"
    }

    /** Returns true if [text] looks like an HTML document/webpage rather than lyrics. */
    fun looksLikeHtml(text: String): Boolean = looksLikeHtmlBody(text)

    private fun isValidLyricsPayload(json: JSONObject): Boolean {
        val trackName = json.optString("trackName", "")
        if (trackName.contains("NO LYRICS FOUND", ignoreCase = true)) return false
        if (looksLikeHtml(trackName) || looksLikeHtml(json.optString("artistName", ""))) return false

        val plain = json.optString("plain", "")
        if (plain.isNotBlank() && looksLikeHtml(plain)) return false

        val lines = json.optJSONArray("lines")
        if (lines != null) {
            for (i in 0 until lines.length()) {
                val item = lines.optJSONObject(i) ?: continue
                if (looksLikeHtml(item.optString("text", ""))) return false
                if (looksLikeHtml(item.optString("translation", ""))) return false
                if (looksLikeHtml(item.optString("romanization", ""))) return false
            }
        }

        val hasLines = lines != null && lines.length() > 0
        val hasPlain = plain.isNotBlank() && !isPlaceholderText(plain)
        return hasLines || hasPlain
    }

    private fun writeCacheSafely(cacheFile: File?, payload: JSONObject) {
        if (cacheFile == null || !isValidLyricsPayload(payload)) return
        try {
            cacheFile.writeText(payload.toString())
        } catch (_: Exception) {
            // Best-effort disk cache write.
        }
    }

    private fun linesToJsonArray(lines: List<LyricsLine>): JSONArray = JSONArray().apply {
        lines.forEach { ln ->
            val obj = JSONObject()
                .put("timeMs", clampTimeMs(ln.startTimeMs))
                .put("text", ln.text)
            if (!ln.translation.isNullOrBlank()) obj.put("translation", ln.translation)
            if (!ln.romanization.isNullOrBlank()) obj.put("romanization", ln.romanization)
            put(obj)
        }
    }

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
                val item = linesArray.optJSONObject(i) ?: continue
                val lineText = item.optString("text", "")
                if (looksLikeHtml(lineText)) continue
                result.add(
                    LyricsLine(
                        startTimeMs = clampTimeMs(item.optLong("timeMs", 0L)),
                        text = lineText,
                        translation = item.optString("translation").takeIf { it.isNotBlank() && !looksLikeHtml(it) },
                        romanization = item.optString("romanization").takeIf { it.isNotBlank() && !looksLikeHtml(it) }
                    )
                )
            }
        }
        if (result.isEmpty()) {
            val plain = json.optString("plain", "")
            if (plain.isNotBlank() && !looksLikeHtml(plain) && !isPlaceholderText(plain)) {
                plain.lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEachIndexed { idx, line ->
                        result.add(
                            LyricsLine(
                                startTimeMs = clampTimeMs(idx * PLAIN_LINE_STEP_MS),
                                text = line
                            )
                        )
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
                if (item.trackName.contains("NO LYRICS FOUND", ignoreCase = true)) continue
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
        } catch (e: CancellationException) {
            throw e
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
                    .header("User-Agent", USER_AGENT)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                    val body = response.body?.string().orEmpty()
                    val isHtml = contentType.contains("text/html") || contentType.contains("application/xhtml") || looksLikeHtml(body)
                    if (response.isSuccessful && body.isNotBlank() && !isHtml) {
                        val array = JSONArray(body)
                        for (i in 0 until array.length().coerceAtMost(10)) {
                            val item = array.optJSONObject(i) ?: continue
                            val trackName = item.optString("trackName", item.optString("name", "Unknown"))
                            if (trackName.contains("NO LYRICS FOUND", ignoreCase = true)) continue
                            val synced = item.optString("syncedLyrics", "").takeUnless(::isPlaceholderText).orEmpty()
                            val plain = item.optString("plainLyrics", "").takeUnless(::isPlaceholderText).orEmpty()
                            if (synced.isBlank() && plain.isBlank()) continue
                            val hasWordSync = item.optBoolean("hasWordSync", false)
                            val rawText = synced.ifBlank { plain }
                            val cleanLines = rawText.lines()
                                .map { it.replace(lrcTimestampTokenRegex, "").replace(inlineWordTagRegex, "").trim() }
                                .filter { it.isNotBlank() }
                            val preview = cleanLines.take(8).joinToString("\n")

                            results.add(
                                LyricsSearchResult(
                                    id = item.optString("id", i.toString()),
                                    providerName = if (hasWordSync) "BetterLyrics" else "LrcLib",
                                    trackName = trackName,
                                    artistName = item.optString("artistName", "Unknown"),
                                    albumName = item.optString("albumName").takeIf { it.isNotBlank() },
                                    durationSec = item.optInt("duration", 0).coerceAtLeast(0),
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
            } catch (e: CancellationException) {
                throw e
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
        if (rawLrc.isBlank()) return emptyList()
        val trimmed = rawLrc.trim()
        if (looksLikeHtml(trimmed)) return emptyList()

        // 1. MLX format
        if (MlxFormat.isMlxFormat(trimmed)) {
            val parsedMlx = try {
                MlxFormat.parse(trimmed).toLyricsLines()
            } catch (_: Exception) {
                emptyList()
            }
            if (parsedMlx.isNotEmpty()) {
                return parsedMlx
                    .map { it.copy(startTimeMs = clampTimeMs(it.startTimeMs)) }
                    .sortedBy { it.startTimeMs }
            }
        }

        // 2. TTML XML format
        if (trimmed.startsWith("<") &&
            (trimmed.contains("<tt", ignoreCase = true) ||
                trimmed.contains("http://www.w3.org/ns/ttml", ignoreCase = true))
        ) {
            val parsedTtml = try {
                TTMLParser.parseTTML(trimmed)
            } catch (_: Exception) {
                emptyList()
            }
            if (parsedTtml.isNotEmpty()) {
                return parsedTtml
                    .map { line ->
                        LyricsLine(
                            startTimeMs = secondsToClampedMs(line.startTime),
                            text = line.text,
                            translation = line.providerTranslationText?.takeIf { it.isNotBlank() },
                            romanization = line.providerRomanizedText?.takeIf { it.isNotBlank() }
                        )
                    }
                    .sortedBy { it.startTimeMs }
            }
        }

        // 3. QRC format
        if (try { QRCParser.isQrc(trimmed) } catch (_: Exception) { false }) {
            val parsedQrc = try {
                QRCParser.parseQrc(trimmed)
            } catch (_: Exception) {
                emptyList()
            }
            if (parsedQrc.isNotEmpty()) {
                return parsedQrc
                    .map { line ->
                        LyricsLine(
                            startTimeMs = secondsToClampedMs(line.startTime),
                            text = line.text
                        )
                    }
                    .sortedBy { it.startTimeMs }
            }
        }

        // 4. Enhanced word-sync LRC
        val parsedEnhanced = try {
            EnhancedLrc.parse(trimmed)
        } catch (_: Exception) {
            emptyList()
        }
        if (parsedEnhanced.isNotEmpty()) {
            return parsedEnhanced
                .map { line ->
                    LyricsLine(
                        startTimeMs = clampTimeMs(line.timeMs),
                        text = line.text
                    )
                }
                .sortedBy { it.startTimeMs }
        }

        // 5. Standard LRC (supports multi-timestamp lines and flexible minute/fraction digits)
        val result = mutableListOf<LyricsLine>()
        for (rawLine in rawLrc.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = lrcTimestampTokenRegex.findAll(line).toList()
            if (matches.isEmpty() || matches.first().range.first != 0) continue

            // Collect contiguous leading timestamps like [00:12.00][01:24.00]Text
            val timestamps = mutableListOf<Long>()
            var textStart = 0
            for (match in matches) {
                if (match.range.first != textStart) break
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = parseFractionMs(fracRaw)
                timestamps.add(clampTimeMs(minutes * 60_000L + seconds * 1_000L + millis))
                textStart = match.range.last + 1
            }
            if (timestamps.isEmpty()) continue
            val text = line.substring(textStart).replace(inlineWordTagRegex, "").trim()
            if (looksLikeHtml(text)) continue
            for (timeMs in timestamps) {
                result.add(LyricsLine(startTimeMs = timeMs, text = text))
            }
        }
        return result.sortedBy { it.startTimeMs }
    }

    private fun parseFractionMs(fraction: String): Long {
        if (fraction.isEmpty()) return 0L
        return when (fraction.length) {
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            3 -> fraction.toLongOrNull() ?: 0L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        durationSec: Int = 0
    ): JSONObject = withContext(Dispatchers.IO) {
        val cleanTitle = cleanSongTitle(title)
        val cleanArtist = artist.replace(Regex("""(?i)\s*-\s*Topic$"""), "").trim()
        val rawKey = "${cleanArtist}_${cleanTitle}".replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase().trim('_')
        val cacheFile = if (rawKey.isNotEmpty()) File(lyricsCacheDir, "$rawKey.json") else null

        if (cacheFile != null && cacheFile.exists()) {
            try {
                val cachedContent = cacheFile.readText()
                if (cachedContent.isBlank() ||
                    cachedContent.contains("NO LYRICS FOUND", ignoreCase = true) ||
                    looksLikeHtml(cachedContent)
                ) {
                    cacheFile.delete()
                } else {
                    val cachedJson = JSONObject(cachedContent)
                    if (isValidLyricsPayload(cachedJson)) {
                        return@withContext cachedJson
                    } else {
                        cacheFile.delete()
                    }
                }
            } catch (_: Exception) {
                runCatching { cacheFile.delete() }
            }
        }

        var plainFallback: JSONObject? = null

        // 0. Installed local module lyrics providers (highest priority when enabled)
        if (isProviderEnabled("MODULE")) {
            val mod = try {
                com.theneotic.vinyltune.data.remote.lyrics.providers.ModuleLyricsProvider.fetch(
                    context = context,
                    title = cleanTitle,
                    artist = cleanArtist,
                    durationSec = durationSec,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (mod != null) {
                val parsedLines = parseLrcLines(mod.syncedLyrics.orEmpty())
                val plain = mod.plainLyrics.orEmpty().takeUnless(::isPlaceholderText).orEmpty()
                if (parsedLines.isNotEmpty() || plain.isNotBlank()) {
                    val result = JSONObject()
                        .put("hasSynced", parsedLines.isNotEmpty())
                        .put("plain", plain)
                        .put("lines", linesToJsonArray(parsedLines))
                        .put("trackName", mod.trackName)
                        .put("artistName", mod.artistName)
                        .put("provider", mod.providerName)
                    if (parsedLines.isNotEmpty()) {
                        writeCacheSafely(cacheFile, result)
                        return@withContext result
                    } else if (plainFallback == null) {
                        plainFallback = result
                    }
                }
            }
        }

        // 1. Multi-Provider Registry (fast synced -> secondary synced -> plain)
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
                if (!isPlaceholderText(rawLyrics)) {
                    val parsed = parseLrcLines(rawLyrics)
                    val parsedLines = linesToJsonArray(parsed)
                    val result = JSONObject().apply {
                        put("hasSynced", parsedLines.length() > 0)
                        put("plain", if (parsedLines.length() == 0) rawLyrics else "")
                        put("lines", parsedLines)
                        put("trackName", title)
                        put("artistName", artist)
                        put("provider", providerName)
                    }

                    if (parsedLines.length() > 0) {
                        writeCacheSafely(cacheFile, result)
                        GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics from $providerName for: $title ($artist)")
                        return@withContext result
                    } else if (plainFallback == null) {
                        plainFallback = result
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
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
                .header("User-Agent", USER_AGENT)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                val body = response.body?.string().orEmpty()
                val isHtml = contentType.contains("text/html") || contentType.contains("application/xhtml") || looksLikeHtml(body)

                if (response.isSuccessful && body.isNotBlank() && !isHtml) {
                    val json = JSONObject(body)
                    val syncedLyricsRaw = json.optString("syncedLyrics", "").takeUnless(::isPlaceholderText).orEmpty()
                    val plainLyrics = json.optString("plainLyrics", "").takeUnless(::isPlaceholderText).orEmpty()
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

                        if (parsedLines.length() > 0) {
                            writeCacheSafely(cacheFile, result)
                            GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via LrcLib: $title ($artist)")
                            return@withContext result
                        } else if (plainFallback == null) {
                            plainFallback = result
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "LrcLib direct get failed: ${e.message}")
        }

        // 3. Fallback: Search online with duration matching
        try {
            val searchResults = searchOnlineLyrics("$cleanTitle $cleanArtist")
                .filterNot { it.trackName.contains("NO LYRICS FOUND", ignoreCase = true) }
            val bestSynced = if (durationSec > 0) {
                searchResults
                    .filter { it.isSynced && !it.syncedLyrics.isNullOrBlank() && !isPlaceholderText(it.syncedLyrics) }
                    .minByOrNull { abs(it.durationSec - durationSec) }
                    ?: searchResults.firstOrNull { it.isSynced && !it.syncedLyrics.isNullOrBlank() && !isPlaceholderText(it.syncedLyrics) }
            } else {
                searchResults.firstOrNull { it.isSynced && !it.syncedLyrics.isNullOrBlank() && !isPlaceholderText(it.syncedLyrics) }
            }

            if (bestSynced != null) {
                val parsedLines = linesToJsonArray(parseLrcLines(bestSynced.syncedLyrics.orEmpty()))
                val plain = bestSynced.plainLyrics.orEmpty().takeUnless(::isPlaceholderText).orEmpty()
                if (parsedLines.length() > 0 || plain.isNotBlank()) {
                    val result = JSONObject().apply {
                        put("hasSynced", parsedLines.length() > 0)
                        put("plain", plain)
                        put("lines", parsedLines)
                        put("trackName", bestSynced.trackName)
                        put("artistName", bestSynced.artistName)
                        put("provider", bestSynced.providerName)
                    }
                    if (parsedLines.length() > 0) {
                        writeCacheSafely(cacheFile, result)
                        GlobalLog.append(android.util.Log.INFO, "Lyrics", "Fetched synced lyrics via fallback: ${bestSynced.trackName}")
                        return@withContext result
                    } else if (plainFallback == null) {
                        plainFallback = result
                    }
                }
            }

            if (plainFallback == null) {
                val bestPlain = searchResults.firstOrNull { !it.plainLyrics.isNullOrBlank() && !isPlaceholderText(it.plainLyrics) }
                if (bestPlain != null) {
                    plainFallback = JSONObject().apply {
                        put("hasSynced", false)
                        put("plain", bestPlain.plainLyrics.orEmpty())
                        put("lines", JSONArray())
                        put("trackName", bestPlain.trackName)
                        put("artistName", bestPlain.artistName)
                        put("provider", bestPlain.providerName)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "Lyrics", "Lyrics search fallback failed: ${e.message}")
        }

        if (plainFallback != null) {
            writeCacheSafely(cacheFile, plainFallback!!)
            return@withContext plainFallback!!
        }

        JSONObject().apply {
            put("hasSynced", false)
            put("plain", "")
            put("lines", JSONArray())
        }
    }

    private fun parseLrc(rawLrc: String): JSONArray = linesToJsonArray(parseLrcLines(rawLrc))
}
