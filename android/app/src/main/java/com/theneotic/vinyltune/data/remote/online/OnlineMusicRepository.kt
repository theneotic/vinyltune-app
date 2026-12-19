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
    private val client = com.theneotic.vinyltune.data.Http.client.newBuilder()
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

    private val httpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val streamCache = ConcurrentHashMap<String, Pair<String, Long>>()

    companion object {
        const val FILTER_SONG = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val FILTER_ALBUM = "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D"
        const val FILTER_ARTIST = "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D"
        const val FILTER_COMMUNITY_PLAYLIST = "EgeKAQQoAEABagoQAxAEEAoQCRAF"

        private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val PLAYER_URL = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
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

        // Spotify Virtual ID resolution to YouTube Music
        if (videoId.startsWith("spotify_")) {
            try {
                val db = com.theneotic.vinyltune.core.database.VinyltuneDatabase.getInstance(context)
                val song = db.songDao().getSongById(videoId)
                if (song != null) {
                    com.theneotic.vinyltune.core.modules.ModuleMediaResolver.resolveStreamUrl(context, song.title, song.artistName, 0)?.let {
                        streamCache[videoId] = Pair(it, System.currentTimeMillis())
                        return@withContext it
                    }
                    val searchResults = searchOnlineTyped("${song.title} ${song.artistName}", FILTER_SONG)
                    val targetSong = searchResults.filterIsInstance<SearchItemResult.Song>().firstOrNull()
                    if (targetSong != null) {
                        val resolved = resolveStreamUrl(targetSong.song.songId, cookies)
                        if (resolved != null) {
                            streamCache[videoId] = Pair(resolved, System.currentTimeMillis())
                            return@withContext resolved
                        }
                    }
                }
            } catch (e: Exception) {
                GlobalLog.append(android.util.Log.WARN, "StreamResolver", "Spotify track stream resolution notice: ${e.message}")
            }
        }

        // 1. In-memory cache check (valid for 2 hours)
        streamCache[videoId]?.let { (cachedUrl, timestamp) ->
            if (System.currentTimeMillis() - timestamp < 7200_000L) {
                return@withContext cachedUrl
            } else {
                streamCache.remove(videoId)
            }
        }

        val visitorData = getOrFetchVisitorData()

        // 2. High-Performance Battle-Tested Native Stream Extraction via NewPipe Extractor
        try {
            ensureNewPipeInitialized()
            val streamInfo = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
            val audioStreams = streamInfo.audioStreams
            if (!audioStreams.isNullOrEmpty()) {
                val bestAudio = audioStreams.maxByOrNull { it.averageBitrate } ?: audioStreams.first()
                val url = bestAudio.url
                if (!url.isNullOrBlank()) {
                    streamCache[videoId] = Pair(url, System.currentTimeMillis())
                    GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved pristine audio stream for $videoId (bitrate: ${bestAudio.averageBitrate} kbps, itag: ${bestAudio.itag})")
                    return@withContext url
                }
            }
            val hls = streamInfo.hlsUrl
            if (!hls.isNullOrBlank()) {
                streamCache[videoId] = Pair(hls, System.currentTimeMillis())
                GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved pristine HLS stream for $videoId")
                return@withContext hls
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "NewPipe extraction notice for $videoId: ${e.message}")
        }

        // Strategy 1.5: InnerTubeX core-main multi-client player resolution (WEB_REMIX -> IOS -> TV)
        try {
            val innerTubeClients = listOf(
                com.theneotic.vinyltune.data.innertube.core.models.YouTubeClient.WEB_REMIX,
                com.theneotic.vinyltune.data.innertube.core.models.YouTubeClient.IOS,
                com.theneotic.vinyltune.data.innertube.core.models.YouTubeClient.TVHTML5_SIMPLY_EMBEDDED_PLAYER,
            )
            for (client in innerTubeClients) {
                val playerResult = com.theneotic.vinyltune.data.innertube.core.YouTube.player(
                    videoId = videoId,
                    client = client,
                    setLogin = !cookies.isNullOrBlank()
                ).getOrNull()
                val bestFormat = playerResult?.streamingData?.adaptiveFormats
                    ?.filter { it.mimeType.startsWith("audio/") && !it.url.isNullOrBlank() }
                    ?.maxByOrNull { it.bitrate ?: 0 }
                val coreUrl = bestFormat?.url
                if (!coreUrl.isNullOrBlank()) {
                    streamCache[videoId] = Pair(coreUrl, System.currentTimeMillis())
                    GlobalLog.append(android.util.Log.INFO, "StreamResolver", "Resolved via InnerTubeX (${client.clientName}) for $videoId (${bestFormat.mimeType})")
                    return@withContext coreUrl
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "StreamResolver", "InnerTubeX core resolution notice for $videoId: ${e.message}")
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

    suspend fun fetchMoodAndGenres(cookies: String? = null): List<MoodAndGenreItem> = withContext(Dispatchers.IO) {
        val defaultList = listOf(
            MoodAndGenreItem("Energize", 0xFFF57F17L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0lOcllPVEJ3MVE9"),
            MoodAndGenreItem("Rock", 0xFFD32F2FL, "FEmusic_moods_and_genres_category", "ggMPOg1uX0dFblJFRWxlY3Ryb25pYw=="),
            MoodAndGenreItem("Commute", 0xFFFBC02DL, "FEmusic_moods_and_genres_category", "ggMPOg1uX0ZPQ1VTRVJJRVNE"),
            MoodAndGenreItem("Hip-hop", 0xFFE64A19L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0hpYkhvcA=="),
            MoodAndGenreItem("2000s", 0xFF388E3CL, "FEmusic_moods_and_genres_category", "ggMPOg1uXzIwMDBz"),
            MoodAndGenreItem("Pop", 0xFFAB47BCL, "FEmusic_moods_and_genres_category", "ggMPOg1uX1BvcA=="),
            MoodAndGenreItem("African", 0xFF2E7D32L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0FmcmljYW4="),
            MoodAndGenreItem("Indie & alternative", 0xFF5D4037L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0luZGll"),
            MoodAndGenreItem("Indian indie", 0xFF00796BL, "FEmusic_moods_and_genres_category", "ggMPOg1uX0luZGlhbg=="),
            MoodAndGenreItem("Chill", 0xFF0288D1L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0NoaWxs"),
            MoodAndGenreItem("Focus", 0xFF512DA8L, "FEmusic_moods_and_genres_category", "ggMPOg1uX0ZvY3Vz"),
            MoodAndGenreItem("Party", 0xFFC2185BL, "FEmusic_moods_and_genres_category", "ggMPOg1uX1BhcnR5"),
            MoodAndGenreItem("Romance", 0xFFC62828L, "FEmusic_moods_and_genres_category", "ggMPOg1uX1JvbWFuY2U="),
            MoodAndGenreItem("Sleep", 0xFF1976D2L, "FEmusic_moods_and_genres_category", "ggMPOg1uX1NsZWVw"),
            MoodAndGenreItem("Workout", 0xFFE65100L, "FEmusic_moods_and_genres_category", "ggMPOg1uX1dvcmtvdXQ=")
        )

        try {
            val visitorData = getOrFetchVisitorData()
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
                put("browseId", "FEmusic_moods_and_genres")
            }

            val reqBuilder = Request.Builder()
                .url(BROWSE_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth -> reqBuilder.header("Authorization", auth) }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext defaultList
                val jsonStr = resp.body?.string().orEmpty()
                val parsed = parseMoodAndGenresJson(jsonStr)
                if (parsed.isNotEmpty()) parsed else defaultList
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineExplore", "fetchMoodAndGenres error: ${e.message}")
            defaultList
        }
    }

    private fun parseMoodAndGenresJson(jsonStr: String): List<MoodAndGenreItem> {
        val list = mutableListOf<MoodAndGenreItem>()
        try {
            val root = JSONObject(jsonStr)
            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs") ?: return emptyList()

            if (tabs.length() == 0) return emptyList()
            val sections = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return emptyList()

            for (s in 0 until sections.length()) {
                val sec = sections.getJSONObject(s)
                val grid = sec.optJSONObject("gridRenderer") ?: continue
                val items = grid.optJSONArray("items") ?: continue
                for (i in 0 until items.length()) {
                    val it = items.getJSONObject(i)
                    val btn = it.optJSONObject("musicNavigationButtonRenderer") ?: continue
                    val title = btn.optJSONObject("buttonText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: continue
                    val colorHex = btn.optJSONObject("solid")?.optLong("leftStripeColor") ?: 0xFF424242L
                    val ep = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
                    val browseId = ep?.optString("browseId") ?: continue
                    val params = ep.optString("params", null)
                    list.add(MoodAndGenreItem(title, colorHex, browseId, params))
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineExploreParser", "parseMoodAndGenres error: ${e.message}")
        }
        return list
    }

    suspend fun fetchBrowseResult(browseId: String, params: String?, cookies: String? = null): BrowseCategoryResult = withContext(Dispatchers.IO) {
        try {
            val visitorData = getOrFetchVisitorData()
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
                put("browseId", browseId)
                if (!params.isNullOrBlank()) {
                    put("params", params)
                }
            }

            val reqBuilder = Request.Builder()
                .url(BROWSE_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth -> reqBuilder.header("Authorization", auth) }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext BrowseCategoryResult("Browse", emptyList())
                val jsonStr = resp.body?.string().orEmpty()
                parseBrowseResultJson(jsonStr)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineBrowse", "fetchBrowseResult error: ${e.message}")
            BrowseCategoryResult("Browse", emptyList())
        }
    }

    private fun parseBrowseResultJson(jsonStr: String): BrowseCategoryResult {
        val sectionsList = mutableListOf<BrowseCategorySection>()
        var mainTitle = "Browse"

        try {
            val root = JSONObject(jsonStr)
            val header = root.optJSONObject("header")?.optJSONObject("musicHeaderRenderer")
            mainTitle = header?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Curated Selection"

            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs") ?: return BrowseCategoryResult(mainTitle, emptyList())

            if (tabs.length() == 0) return BrowseCategoryResult(mainTitle, emptyList())
            val sections = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return BrowseCategoryResult(mainTitle, emptyList())

            for (s in 0 until sections.length()) {
                val sec = sections.getJSONObject(s)
                val shelf = sec.optJSONObject("musicCarouselShelfRenderer") ?: sec.optJSONObject("musicShelfRenderer") ?: continue
                val shelfTitle = shelf.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")
                    ?.optJSONArray("runs")
                    ?.optJSONObject(0)
                    ?.optString("text") ?: "Featured"

                val contents = shelf.optJSONArray("contents") ?: continue
                val sectionSongs = mutableListOf<SongEntity>()

                for (i in 0 until contents.length()) {
                    val it = contents.getJSONObject(i)
                    val renderer = it.optJSONObject("musicTwoRowItemRenderer")
                        ?: it.optJSONObject("musicResponsiveListItemRenderer") ?: continue

                    val videoId = renderer.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("watchEndpoint")?.optString("videoId")
                        ?: renderer.optJSONObject("playlistItemData")?.optString("videoId")
                        ?: renderer.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId")

                    if (videoId.isNullOrBlank()) continue

                    val title = renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "Selected Track"

                    val artist = renderer.optJSONObject("subtitle")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "YouTube Music"

                    val thumbs = renderer.optJSONObject("thumbnailRenderer")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                        ?: renderer.optJSONObject("thumbnail")
                            ?.optJSONObject("musicThumbnailRenderer")
                            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")

                    val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                    } else null

                    sectionSongs.add(
                        SongEntity(
                            songId = videoId,
                            title = title,
                            artistId = null,
                            artistName = artist,
                            coverUrl = coverUrl,
                            durationMs = 210000L,
                            inLibrary = false
                        )
                    )
                }

                if (sectionSongs.isNotEmpty()) {
                    sectionsList.add(BrowseCategorySection(shelfTitle, sectionSongs))
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineBrowseParser", "parseBrowseResult error: ${e.message}")
        }

        return BrowseCategoryResult(mainTitle, sectionsList)
    }

    suspend fun fetchRadioQueue(videoId: String, cookies: String? = null): List<SongEntity> = withContext(Dispatchers.IO) {
        val list = mutableListOf<SongEntity>()
        try {
            val visitorData = getOrFetchVisitorData()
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
                put("playlistId", "RDAMVM$videoId")
            }

            val reqBuilder = Request.Builder()
                .url(NEXT_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth -> reqBuilder.header("Authorization", auth) }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val jsonStr = resp.body?.string().orEmpty()
                parseRadioQueueJson(jsonStr, list)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineRadio", "fetchRadioQueue error: ${e.message}")
        }
        list
    }

    private fun parseRadioQueueJson(jsonStr: String, results: MutableList<SongEntity>) {
        try {
            val root = JSONObject(jsonStr)
            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
                ?.optJSONObject("tabbedRenderer")
                ?.optJSONObject("watchNextTabbedResultsRenderer")
                ?.optJSONArray("tabs") ?: return

            if (tabs.length() == 0) return
            val playlistPanel = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicQueueRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("playlistPanelRenderer")
                ?.optJSONArray("contents") ?: return

            for (i in 0 until playlistPanel.length()) {
                val it = playlistPanel.getJSONObject(i)
                val renderer = it.optJSONObject("playlistPanelVideoRenderer") ?: continue
                val videoId = renderer.optString("videoId")
                if (videoId.isNullOrBlank()) continue

                val title = renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Track"
                val artist = renderer.optJSONObject("longBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Artist"

                val thumbs = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                    thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                } else null

                results.add(
                    SongEntity(
                        songId = videoId,
                        title = title,
                        artistId = null,
                        artistName = artist,
                        coverUrl = coverUrl,
                        durationMs = 210000L,
                        inLibrary = false
                    )
                )
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineRadioParser", "parseRadioQueue error: ${e.message}")
        }
    }

    suspend fun fetchPlaylistOrAlbum(
        id: String,
        cookies: String? = null
    ): Pair<BrowsePlaylistHeader, List<SongEntity>> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<SongEntity>()
        var header = BrowsePlaylistHeader(id, "Curated Collection", "YouTube Music", null, 0)
        try {
            val visitorData = getOrFetchVisitorData()
            val browseId = if (id.startsWith("VL") || id.startsWith("MPREb_")) id else "VL$id"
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
                put("browseId", browseId)
            }

            val reqBuilder = Request.Builder()
                .url(BROWSE_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth -> reqBuilder.header("Authorization", auth) }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Pair(header, songs)
                val jsonStr = resp.body?.string().orEmpty()
                val root = JSONObject(jsonStr)

                val headerObj = root.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")
                    ?: root.optJSONObject("header")?.optJSONObject("musicResponsiveHeaderRenderer")
                    ?: root.optJSONObject("header")?.optJSONObject("musicVisualHeaderRenderer")

                val title = headerObj?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Curated Playlist"
                val subtitleRuns = headerObj?.optJSONObject("subtitle")?.optJSONArray("runs")
                    ?: headerObj?.optJSONObject("straplineTextOne")?.optJSONArray("runs")
                val author = subtitleRuns?.optJSONObject(0)?.optString("text") ?: "YouTube Music"

                val thumbs = headerObj?.optJSONObject("thumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    ?: headerObj?.optJSONObject("thumbnail")
                    ?.optJSONObject("croppedSquareThumbnailRenderer")
                    ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")

                val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                    thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                } else null

                val tabs = root.optJSONObject("contents")
                    ?.optJSONObject("singleColumnBrowseResultsRenderer")
                    ?.optJSONArray("tabs")

                val sectionList = if (tabs != null && tabs.length() > 0) {
                    tabs.getJSONObject(0).optJSONObject("tabRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("sectionListRenderer")
                        ?.optJSONArray("contents")
                } else null

                if (sectionList != null) {
                    for (s in 0 until sectionList.length()) {
                        val sec = sectionList.getJSONObject(s)
                        val shelf = sec.optJSONObject("musicPlaylistShelfRenderer")
                            ?: sec.optJSONObject("musicShelfRenderer") ?: continue
                        val contents = shelf.optJSONArray("contents") ?: continue

                        for (i in 0 until contents.length()) {
                            val it = contents.getJSONObject(i)
                            val renderer = it.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                            val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
                                ?: renderer.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
                                    ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
                                    ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
                                ?: renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")

                            if (videoId.isNullOrBlank()) continue

                            val flexCols = renderer.optJSONArray("flexColumns") ?: continue
                            if (flexCols.length() == 0) continue

                            val trackTitle = flexCols.getJSONObject(0)
                                .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Track"

                            var artistName = author
                            var albumName: String? = null
                            if (flexCols.length() > 1) {
                                val runs = flexCols.getJSONObject(1)
                                    .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")?.optJSONArray("runs")
                                if (runs != null && runs.length() > 0) {
                                    val parts = mutableListOf<String>()
                                    for (r in 0 until runs.length()) {
                                        val t = runs.getJSONObject(r).optString("text")
                                        if (t != " • " && t != "•") parts.add(t)
                                    }
                                    if (parts.isNotEmpty()) artistName = parts[0]
                                    if (parts.size > 1) albumName = parts[1]
                                }
                            }

                            val itemThumbs = renderer.optJSONObject("thumbnail")
                                ?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val trackCover = if (itemThumbs != null && itemThumbs.length() > 0) {
                                itemThumbs.getJSONObject(itemThumbs.length() - 1).optString("url")
                            } else coverUrl

                            songs.add(
                                SongEntity(
                                    songId = videoId,
                                    title = trackTitle,
                                    artistId = null,
                                    artistName = artistName,
                                    albumTitle = albumName,
                                    coverUrl = trackCover,
                                    durationMs = 210000L,
                                    inLibrary = false
                                )
                            )
                        }
                    }
                }

                header = BrowsePlaylistHeader(id, title, author, coverUrl, songs.size)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlinePlaylist", "fetchPlaylistOrAlbum error: ${e.message}")
        }
        Pair(header, songs)
    }

    suspend fun searchOnlineTyped(
        query: String,
        filter: String? = null,
        cookies: String? = null
    ): List<SearchItemResult> = withContext(Dispatchers.IO) {
        val list = mutableListOf<SearchItemResult>()
        if (query.isBlank()) return@withContext list
        try {
            val visitorData = getOrFetchVisitorData()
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
                put("query", query)
                if (!filter.isNullOrBlank()) {
                    put("params", filter)
                }
            }

            val reqBuilder = Request.Builder()
                .url(SEARCH_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", ORIGIN)
                .header("Referer", "$ORIGIN/")
                .post(reqBody.toString().toRequestBody("application/json".toMediaType()))

            if (!cookies.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookies)
                extractSapisidHash(cookies)?.let { auth -> reqBuilder.header("Authorization", auth) }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext list
                val jsonStr = response.body?.string().orEmpty()
                parseTypedSearchResults(jsonStr, filter, list)
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineSearchTyped", "Search error: ${e.message}")
        }
        list
    }

    private fun parseTypedSearchResults(jsonStr: String, currentFilter: String?, list: MutableList<SearchItemResult>) {
        try {
            val root = JSONObject(jsonStr)
            val tabs = root.optJSONObject("contents")
                ?.optJSONObject("tabbedSearchResultsRenderer")
                ?.optJSONArray("tabs") ?: return

            if (tabs.length() == 0) return
            val sectionList = tabs.getJSONObject(0)
                .optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return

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

                    val navEndpoint = renderer.optJSONObject("navigationEndpoint")
                    val browseEndpoint = navEndpoint?.optJSONObject("browseEndpoint")
                    val browseId = browseEndpoint?.optString("browseId").orEmpty()
                    val pageType = browseEndpoint?.optJSONObject("browseEndpointContextSupportedConfigs")
                        ?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()

                    val flexCols = renderer.optJSONArray("flexColumns") ?: continue
                    if (flexCols.length() == 0) continue

                    val title = flexCols.getJSONObject(0)
                        .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "Unknown"

                    val subtitleRuns = if (flexCols.length() > 1) {
                        flexCols.getJSONObject(1)
                            .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                            ?.optJSONObject("text")?.optJSONArray("runs")
                    } else null

                    val parts = mutableListOf<String>()
                    if (subtitleRuns != null) {
                        for (r in 0 until subtitleRuns.length()) {
                            val t = subtitleRuns.getJSONObject(r).optString("text")
                            if (t != " • " && t != "•") parts.add(t)
                        }
                    }

                    val thumbs = renderer.optJSONObject("thumbnail")
                        ?.optJSONObject("musicThumbnailRenderer")
                        ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val coverUrl = if (thumbs != null && thumbs.length() > 0) {
                        thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                    } else null

                    // Determine type
                    if (currentFilter == FILTER_ALBUM || browseId.startsWith("MPREb_") || pageType == "MUSIC_PAGE_TYPE_ALBUM") {
                        val artist = parts.firstOrNull { it != "Album" && it != "Single" && it != "EP" } ?: "Artist"
                        val year = parts.lastOrNull { it.matches(Regex("\\d{4}")) }
                        list.add(SearchItemResult.Album(browseId, title, artist, year, coverUrl))
                    } else if (currentFilter == FILTER_ARTIST || browseId.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST") {
                        val subs = parts.firstOrNull { it.contains("subscribers", ignoreCase = true) } ?: parts.joinToString(" • ")
                        list.add(SearchItemResult.Artist(browseId, title, subs, coverUrl))
                    } else if (currentFilter == FILTER_COMMUNITY_PLAYLIST || browseId.startsWith("VL") || pageType == "MUSIC_PAGE_TYPE_PLAYLIST") {
                        val author = parts.firstOrNull { it != "Playlist" } ?: "YouTube Music"
                        val trackCount = parts.firstOrNull { it.contains("song", ignoreCase = true) || it.contains("track", ignoreCase = true) }
                        list.add(SearchItemResult.Playlist(browseId, title, author, trackCount, coverUrl))
                    } else {
                        // Song
                        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
                            ?: navEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId")
                        if (!videoId.isNullOrBlank()) {
                            val artist = parts.firstOrNull { it != "Song" && it != "Video" } ?: "Unknown Artist"
                            val album = if (parts.size > 2) parts[1] else null
                            list.add(
                                SearchItemResult.Song(
                                    SongEntity(
                                        songId = videoId,
                                        title = title,
                                        artistId = null,
                                        artistName = artist,
                                        albumTitle = album,
                                        coverUrl = coverUrl,
                                        durationMs = 210000L,
                                        inLibrary = false
                                    )
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "OnlineSearchParser", "parseTypedSearchResults error: ${e.message}")
        }
    }
}

data class MoodAndGenreItem(
    val title: String,
    val stripeColor: Long,
    val browseId: String,
    val params: String? = null
)

data class BrowseCategorySection(
    val title: String,
    val items: List<SongEntity>
)

data class BrowseCategoryResult(
    val title: String?,
    val sections: List<BrowseCategorySection>
)

data class BrowsePlaylistHeader(
    val id: String,
    val title: String,
    val author: String,
    val coverUrl: String?,
    val trackCount: Int
)

sealed class SearchItemResult {
    data class Song(val song: SongEntity) : SearchItemResult()
    data class Album(
        val id: String,
        val title: String,
        val artist: String,
        val year: String?,
        val coverUrl: String?
    ) : SearchItemResult()
    data class Artist(
        val id: String,
        val name: String,
        val subscribers: String?,
        val avatarUrl: String?
    ) : SearchItemResult()
    data class Playlist(
        val id: String,
        val title: String,
        val author: String?,
        val trackCount: String?,
        val coverUrl: String?
    ) : SearchItemResult()
}
