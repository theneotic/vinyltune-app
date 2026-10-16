package com.theneotic.vinylogue.data.remote.online

import android.content.Context
import com.theneotic.vinylogue.core.database.entity.SongEntity
import com.theneotic.vinylogue.core.logcat.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class HomeDiscoveryData(
    val quickPicks: List<SongEntity> = emptyList(),
    val trending: List<SongEntity> = emptyList()
)

class OnlineMusicRepository(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val PLAYER_URL = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val ORIGIN = "https://music.youtube.com"
    }

    suspend fun searchOnline(query: String, cookies: String? = null): List<SongEntity> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        try {
            val reqBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20241015.01.00")
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("query", query)
            }

            val reqBuilder = Request.Builder()
                .url(SEARCH_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth ->
                    reqBuilder.header("Authorization", auth)
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val jsonStr = response.body?.string().orEmpty()
                parseSearchResults(jsonStr)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineSearch", "Search error: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchHomeSections(cookies: String? = null): HomeDiscoveryData = withContext(Dispatchers.IO) {
        try {
            val reqBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20241015.01.00")
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("browseId", "FEmusic_home")
            }

            val reqBuilder = Request.Builder()
                .url(BROWSE_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth ->
                    reqBuilder.header("Authorization", auth)
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext HomeDiscoveryData()
                val jsonStr = response.body?.string().orEmpty()
                parseHomeSections(jsonStr)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineHome", "Home browse error: ${e.message}")
            HomeDiscoveryData()
        }
    }

    suspend fun resolveStreamUrl(videoId: String, cookies: String? = null): String? = withContext(Dispatchers.IO) {
        try {
            // First attempt: WEB_REMIX with user cookies or standard player endpoint
            val reqBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20241015.01.00")
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
                put("playbackContext", JSONObject().apply {
                    put("contentPlaybackContext", JSONObject().apply {
                        put("html5Preference", "HTML5_PREF_WANTS")
                        put("signatureTimestamp", 19900)
                    })
                })
            }

            val reqBuilder = Request.Builder()
                .url(PLAYER_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth ->
                    reqBuilder.header("Authorization", auth)
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    val jsonStr = response.body?.string().orEmpty()
                    val jsonObj = JSONObject(jsonStr)
                    val streamingData = jsonObj.optJSONObject("streamingData")
                    if (streamingData != null) {
                        val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats")
                        if (adaptiveFormats != null) {
                            for (i in 0 until adaptiveFormats.length()) {
                                val fmt = adaptiveFormats.getJSONObject(i)
                                val mime = fmt.optString("mimeType", "")
                                if (mime.startsWith("audio/")) {
                                    val url = fmt.optString("url", "")
                                    if (url.isNotBlank()) return@withContext url
                                }
                            }
                        }
                    }
                }
            }

            // Fallback: Android client player endpoint
            val androidBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID")
                        put("clientVersion", "19.29.37")
                        put("androidSdkVersion", 34)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
            }

            val androidReq = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", "com.google.android.youtube/19.29.37 (Linux; U; Android 14)")
                .post(androidBody.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(androidReq).execute().use { response ->
                if (response.isSuccessful) {
                    val jsonStr = response.body?.string().orEmpty()
                    val jsonObj = JSONObject(jsonStr)
                    val streamingData = jsonObj.optJSONObject("streamingData")
                    if (streamingData != null) {
                        val formats = streamingData.optJSONArray("adaptiveFormats")
                        if (formats != null) {
                            for (i in 0 until formats.length()) {
                                val fmt = formats.getJSONObject(i)
                                if (fmt.optString("mimeType").startsWith("audio/")) {
                                    val url = fmt.optString("url")
                                    if (url.isNotBlank()) return@withContext url
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "Resolution error for $videoId: ${e.message}")
        }
        null
    }

    private fun parseSearchResults(jsonStr: String): List<SongEntity> {
        val list = mutableListOf<SongEntity>()
        try {
            val root = JSONObject(jsonStr)
            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("tabbedSearchResultsRenderer")
                ?.optJSONArray("tabs") ?: return emptyList()

            if (tabs.length() == 0) return emptyList()
            val sectionList = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return emptyList()

            for (s in 0 until sectionList.length()) {
                val secObj = sectionList.getJSONObject(s)
                val items = when {
                    secObj.has("musicCardShelfRenderer") -> secObj.getJSONObject("musicCardShelfRenderer").optJSONArray("contents")
                    secObj.has("itemSectionRenderer") -> secObj.getJSONObject("itemSectionRenderer").optJSONArray("contents")
                    secObj.has("musicShelfRenderer") -> secObj.getJSONObject("musicShelfRenderer").optJSONArray("contents")
                    else -> null
                } ?: continue

                for (i in 0 until items.length()) {
                    val it = items.getJSONObject(i)
                    val renderer = it.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
                    if (videoId.isNullOrBlank()) continue

                    val flexCols = renderer.optJSONArray("flexColumns") ?: continue
                    if (flexCols.length() == 0) continue

                    // Title
                    val titleRuns = flexCols.getJSONObject(0)
                        .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")
                        ?.optJSONArray("runs")
                    val title = titleRuns?.optJSONObject(0)?.optString("text") ?: "Unknown Track"

                    // Artist & Album
                    var artist = "Unknown Artist"
                    var albumTitle: String? = null
                    if (flexCols.length() > 1) {
                        val subRuns = flexCols.getJSONObject(1)
                            .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")
                            ?.optJSONArray("runs")
                        if (subRuns != null && subRuns.length() > 0) {
                            val parts = mutableListOf<String>()
                            for (r in 0 until subRuns.length()) {
                                val t = subRuns.getJSONObject(r).optString("text")
                                if (t != " • " && t != "•" && t != "Song" && t != "Video") {
                                    parts.add(t)
                                }
                            }
                            if (parts.isNotEmpty()) artist = parts[0]
                            if (parts.size > 1) albumTitle = parts[1]
                        }
                    }

                    // Thumbnail
                    val thumbs = renderer.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                    val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                    } else null

                    list.add(
                        SongEntity(
                            songId = videoId,
                            title = title,
                            artistId = null,
                            artistName = artist,
                            albumTitle = albumTitle,
                            coverUrl = coverUrl,
                            durationMs = 210000L,
                            inLibrary = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineSearchParser", "Parse error: ${e.message}")
        }
        return list
    }

    private fun parseHomeSections(jsonStr: String): HomeDiscoveryData {
        val quickPicks = mutableListOf<SongEntity>()
        val trending = mutableListOf<SongEntity>()

        try {
            val root = JSONObject(jsonStr)
            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs") ?: return HomeDiscoveryData()

            if (tabs.length() == 0) return HomeDiscoveryData()
            val sections = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return HomeDiscoveryData()

            for (s in 0 until sections.length()) {
                val sec = sections.getJSONObject(s)
                val shelf = sec.optJSONObject("musicCarouselShelfRenderer") ?: sec.optJSONObject("musicShelfRenderer") ?: continue
                val items = shelf.optJSONArray("contents") ?: continue

                val targetList = if (s == 0) quickPicks else trending

                for (i in 0 until items.length()) {
                    val it = items.getJSONObject(i)
                    val renderer = it.optJSONObject("musicResponsiveListItemRenderer")
                        ?: it.optJSONObject("musicTwoRowItemRenderer") ?: continue

                    val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
                        ?: renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
                    if (videoId.isNullOrBlank()) continue

                    val title = renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: renderer.optJSONArray("flexColumns")?.optJSONObject(0)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "Top Track"

                    val artist = renderer.optJSONObject("subtitle")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: renderer.optJSONArray("flexColumns")?.optJSONObject(1)
                            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "Popular Artist"

                    val thumbs = renderer.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                        ?: renderer.optJSONObject("thumbnailRenderer")
                            ?.optJSONObject("musicThumbnailRenderer")
                            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")

                    val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                    } else null

                    targetList.add(
                        SongEntity(
                            songId = videoId,
                            title = title,
                            artistId = null,
                            artistName = artist,
                            coverUrl = coverUrl,
                            durationMs = 200000L,
                            inLibrary = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineHomeParser", "Home parse error: ${e.message}")
        }

        return HomeDiscoveryData(quickPicks = quickPicks, trending = trending)
    }

    private fun extractSapisidHash(cookies: String): String? {
        val sapisid = extractCookie(cookies, "SAPISID") ?: extractCookie(cookies, "__Secure-3PAPISID") ?: return null
        val origin = "https://music.youtube.com"
        val timeSec = System.currentTimeMillis() / 1000
        val payload = "$timeSec $sapisid $origin"
        val hash = sha1(payload)
        return "SAPISIDHASH ${timeSec}_$hash"
    }

    private fun extractCookie(cookieString: String, name: String): String? {
        val parts = cookieString.split(";")
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.startsWith("$name=")) {
                return trimmed.substring(name.length + 1)
            }
        }
        return null
    }

    private fun sha1(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
