package com.theneotic.vinyltune.data.remote.online

import android.content.Context
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.logcat.GlobalLog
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
import java.util.concurrent.ConcurrentHashMap
import java.io.IOException
import java.net.Proxy
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as ExtractorRequest
import org.schabi.newpipe.extractor.downloader.Response as ExtractorResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager

data class HomeDiscoveryData(
    val quickPicks: List<SongEntity> = emptyList(),
    val trending: List<SongEntity> = emptyList()
)

private class NativeStreamDownloader(proxy: Proxy? = null) : Downloader() {
    private val client = OkHttpClient.Builder()
        .proxy(proxy ?: Proxy.NO_PROXY)
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: ExtractorRequest): ExtractorResponse {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = okhttp3.Request.Builder()
            .method(httpMethod, dataToSend?.toRequestBody())
            .url(url)

        var hasUserAgent = false
        headers.forEach { (headerName, headerValueList) ->
            if (headerName.equals("User-Agent", ignoreCase = true) && headerValueList.isNotEmpty()) {
                hasUserAgent = true
            }
            if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                headerValueList.forEach { headerValue ->
                    requestBuilder.addHeader(headerName, headerValue)
                }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }
        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
        }

        val response = client.newCall(requestBuilder.build()).execute()
        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }
        val responseBodyToReturn = response.body?.string().orEmpty()
        val latestUrl = response.request.url.toString()
        return ExtractorResponse(response.code, response.message, response.headers.toMultimap(), responseBodyToReturn, latestUrl)
    }
}

class OnlineMusicRepository(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val streamCache = ConcurrentHashMap<String, Pair<String, Long>>()

    companion object {
        private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val PLAYER_URL = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val ORIGIN = "https://music.youtube.com"
        @Volatile private var cachedVisitorData: String? = null
        private const val VISITOR_URL = "https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false"
        @Volatile private var isNewPipeInitialized = false
    }

    private fun ensureNewPipeInitialized() {
        if (!isNewPipeInitialized) {
            synchronized(OnlineMusicRepository::class.java) {
                if (!isNewPipeInitialized) {
                    try {
                        NewPipe.init(NativeStreamDownloader())
                        isNewPipeInitialized = true
                        GlobalLog.append(android.util.Log.INFO, "StreamEngine", "Initialized Native media extractor successfully")
                    } catch (e: Exception) {
                        GlobalLog.append(android.util.Log.WARN, "StreamEngine", "Extractor notice: ${e.message}")
                    }
                }
            }
        }
    }

    private fun getOrFetchVisitorData(): String {
        cachedVisitorData?.let { return it }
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
            }
            val req = Request.Builder()
                .url(VISITOR_URL)
                .header("User-Agent", USER_AGENT)
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { response ->
                if (response.isSuccessful) {
                    val root = JSONObject(response.body?.string().orEmpty())
                    val vd = root.optJSONObject("responseContext")?.optString("visitorData")
                    if (!vd.isNullOrBlank()) {
                        cachedVisitorData = vd
                        return vd
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "VisitorData", "Failed to fetch visitorData: ${e.message}")
        }
        return cachedVisitorData.orEmpty()
    }

    suspend fun resolveStreamUrl(videoId: String, cookies: String? = null): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null

        // 1. In-memory cache check (valid for 2 hours)
        streamCache[videoId]?.let { (cachedUrl, timestamp) ->
            if (System.currentTimeMillis() - timestamp < 7200_000L) {
                return@withContext cachedUrl
            } else {
                streamCache.remove(videoId)
            }
        }

        val visitorData = getOrFetchVisitorData()

        // Strategy 1: ANDROID_VR Client with Dynamic Visitor ID (Direct High-Fidelity Audio Streams)
        try {
            val vrBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "ANDROID_VR")
                        put("clientVersion", "1.65.10")
                        if (visitorData.isNotBlank()) put("visitorData", visitorData)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
            }

            val vrReqBuilder = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 12L; Quest 3)")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .post(vrBody.toString().toRequestBody("application/json".toMediaType()))

            if (visitorData.isNotBlank()) {
                vrReqBuilder.header("X-Goog-Visitor-Id", visitorData)
            }

            httpClient.newCall(vrReqBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    val root = JSONObject(response.body?.string().orEmpty())
                    val playability = root.optJSONObject("playabilityStatus")?.optString("status")
                    if (playability == "OK") {
                        val streamingData = root.optJSONObject("streamingData")
                        val adaptiveFormats = streamingData?.optJSONArray("adaptiveFormats")
                        if (adaptiveFormats != null) {
                            var bestUrl: String? = null
                            var bestBitrate = -1
                            for (i in 0 until adaptiveFormats.length()) {
                                val fmt = adaptiveFormats.getJSONObject(i)
                                val mime = fmt.optString("mimeType", "")
                                if (mime.startsWith("audio/")) {
                                    val directUrl = fmt.optString("url", "")
                                    val bitrate = fmt.optInt("bitrate", 0)
                                    val itag = fmt.optInt("itag", 0)
                                    if (directUrl.isNotBlank()) {
                                        // Prefer Opus (itag 251) or higher bitrate audio
                                        if (itag == 251 || (bitrate > bestBitrate && bestUrl == null)) {
                                            bestUrl = directUrl
                                            bestBitrate = bitrate
                                            if (itag == 251) break
                                        }
                                    }
                                }
                            }
                            if (!bestUrl.isNullOrBlank()) {
                                streamCache[videoId] = Pair(bestUrl, System.currentTimeMillis())
                                GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved direct stream via ANDROID_VR for $videoId (bitrate: $bestBitrate)")
                                return@withContext bestUrl
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "ANDROID_VR stream attempt for $videoId: ${e.message}")
        }

        // Strategy 2: MWEB Client with Native JavaScript Signature Deobfuscator
        try {
            ensureNewPipeInitialized()
            val mwebBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "MWEB")
                        put("clientVersion", "2.20260708.05.00")
                        if (visitorData.isNotBlank()) put("visitorData", visitorData)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
            }

            val mwebReq = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .post(mwebBody.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(mwebReq).execute().use { response ->
                if (response.isSuccessful) {
                    val root = JSONObject(response.body?.string().orEmpty())
                    val playability = root.optJSONObject("playabilityStatus")?.optString("status")
                    if (playability == "OK") {
                        val streamingData = root.optJSONObject("streamingData")
                        val adaptiveFormats = streamingData?.optJSONArray("adaptiveFormats")
                        if (adaptiveFormats != null) {
                            for (i in 0 until adaptiveFormats.length()) {
                                val fmt = adaptiveFormats.getJSONObject(i)
                                val mime = fmt.optString("mimeType", "")
                                if (mime.startsWith("audio/")) {
                                    val cipher = fmt.optString("signatureCipher", fmt.optString("cipher", ""))
                                    if (cipher.isNotBlank()) {
                                        val params = cipher.split("&").associate {
                                            val idx = it.indexOf("=")
                                            if (idx != -1) java.net.URLDecoder.decode(it.substring(0, idx), "UTF-8") to java.net.URLDecoder.decode(it.substring(idx + 1), "UTF-8")
                                            else it to ""
                                        }
                                        val s = params["s"]
                                        val sp = params["sp"] ?: "sig"
                                        val rawUrl = params["url"]
                                        if (!s.isNullOrBlank() && !rawUrl.isNullOrBlank()) {
                                            val deobfuscated = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, s)
                                            var streamUrl = if (rawUrl.contains("?")) "$rawUrl&$sp=$deobfuscated" else "$rawUrl?$sp=$deobfuscated"
                                            streamUrl = YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, streamUrl)
                                            if (streamUrl.isNotBlank()) {
                                                streamCache[videoId] = Pair(streamUrl, System.currentTimeMillis())
                                                GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved unthrottled MWEB stream for $videoId")
                                                return@withContext streamUrl
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "MWEB decipher attempt for $videoId: ${e.message}")
        }

        // Strategy 3: WEB_REMIX with User Authentication Cookies
        try {
            val reqBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20241015.01.00")
                        put("visitorData", visitorData)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
            }

            val reqBuilder = Request.Builder()
                .url(PLAYER_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .header("X-Goog-Visitor-Id", visitorData)
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth ->
                    reqBuilder.header("Authorization", auth)
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    val root = JSONObject(response.body?.string().orEmpty())
                    val streamingData = root.optJSONObject("streamingData")
                    if (streamingData != null) {
                        val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats")
                        if (adaptiveFormats != null) {
                            for (i in 0 until adaptiveFormats.length()) {
                                val fmt = adaptiveFormats.getJSONObject(i)
                                if (fmt.optString("mimeType").startsWith("audio/")) {
                                    val url = fmt.optString("url", "")
                                    if (url.isNotBlank()) return@withContext url
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "WEB_REMIX stream error: ${e.message}")
        }

        // Strategy 3: Fast Distributed Public Media Nodes
        val mirrorEndpoints = listOf(
            "https://inv.nadeko.net/api/v1/videos/$videoId?fields=adaptiveFormats,formatStreams",
            "https://invidious.nerdvpn.de/api/v1/videos/$videoId?fields=adaptiveFormats,formatStreams",
            "https://yewtu.be/api/v1/videos/$videoId?fields=adaptiveFormats,formatStreams"
        )
        for (mirror in mirrorEndpoints) {
            try {
                val req = Request.Builder()
                    .url(mirror)
                    .header("User-Agent", USER_AGENT)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val adaptive = root.optJSONArray("adaptiveFormats")
                        if (adaptive != null) {
                            for (i in 0 until adaptive.length()) {
                                val item = adaptive.getJSONObject(i)
                                val type = item.optString("type", "")
                                if (type.startsWith("audio/")) {
                                    val u = item.optString("url", "")
                                    if (u.isNotBlank()) {
                                        GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved audio stream via mirror for $videoId")
                                        return@withContext u
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        null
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
                try {
                    val root = JSONObject(jsonStr)
                    val vd = root.optJSONObject("responseContext")?.optString("visitorData")
                    if (!vd.isNullOrBlank()) cachedVisitorData = vd
                } catch (_: Exception) {}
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
                try {
                    val root = JSONObject(jsonStr)
                    val vd = root.optJSONObject("responseContext")?.optString("visitorData")
                    if (!vd.isNullOrBlank()) cachedVisitorData = vd
                } catch (_: Exception) {}
                parseHomeSections(jsonStr)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineHome", "Home browse error: ${e.message}")
            HomeDiscoveryData()
        }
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
