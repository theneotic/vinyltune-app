package com.theneotic.vinyltune.data.remote.lyrics

import com.theneotic.vinyltune.data.Http
import kotlinx.serialization.json.Json
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * Shared plumbing for the lyric providers.
 *
 * They are all raced against each other by [LyricsRepository], so a provider
 * that hangs holds up the whole lookup. [LYRICS_TIMEOUT_SECONDS] is deliberately
 * far shorter than [Http]'s stream-oriented timeouts: a lyric that arrives
 * after the second chorus is of no use to anyone, and the fallbacks behind it
 * are the better answer.
 */
private const val LYRICS_TIMEOUT_SECONDS = 6L

internal const val LYRICS_AGENT = "Vinyltune/11.9.5 (Android; Kotlin)"

val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

private val client by lazy {
    // Derived from the shared client, so the connection pool and DNS stay
    // common — only the deadline differs.
    Http.client.newBuilder()
        .callTimeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
}

// Authenticated routes often have to query an upstream catalogue before
// answering. Keep the fast deadline for the ordinary providers, while giving
// authenticated backends a slightly longer bounded timeout.
private val authenticatedClient by lazy {
    client.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
}

private val HTML_DOCUMENT_MARKERS = listOf(
    "<!doctype",
    "<html",
    "<head",
    "</head>",
    "<meta",
    "<link rel=",
    "<script",
    "<style",
    "<body",
    "</body>",
    "</html>",
    "<title>",
    "fontshare.com"
)

/** Returns true when a response body looks like an HTML document rather than lyrics data. */
internal fun looksLikeHtmlBody(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return false
    val lower = trimmed.lowercase()
    return HTML_DOCUMENT_MARKERS.any { lower.contains(it) }
}

private fun isHtmlContentType(response: Response): Boolean {
    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
    return contentType.contains("text/html") || contentType.contains("application/xhtml")
}

private fun readNonHtmlBody(response: Response): String? {
    if (!response.isSuccessful) return null
    if (isHtmlContentType(response)) return null
    val body = response.body?.string()?.takeIf { it.isNotBlank() } ?: return null
    return if (looksLikeHtmlBody(body)) null else body
}

/** Body of a successful GET, or null for any failure or HTML response. */
internal fun lyricsGet(url: String): String? = runCatching {
    val request = Request.Builder().url(url)
        .header("User-Agent", LYRICS_AGENT)
        .header("Accept", "application/json")
        .build()
    client.newCall(request).execute().use(::readNonHtmlBody)
}.getOrNull()

/** Body of an authenticated provider GET without service-specific browser headers. */
internal fun lyricsGetBearer(url: String, bearer: String): String? = runCatching {
    if (bearer.isBlank()) return null
    val request = Request.Builder().url(url)
        .header("User-Agent", LYRICS_AGENT)
        .header("Accept", "application/json, text/plain, */*")
        .header("Authorization", "Bearer $bearer")
        .build()
    authenticatedClient.newCall(request).execute().use(::readNonHtmlBody)
}.getOrNull()

/**
 * [lyricsGet], with a bearer token and the headers Apple's own web player
 * sends alongside one — `amp-api.music.apple.com` answers a token with no
 * `Origin` at all the same way it answers a wrong one, with a 403.
 */
internal fun lyricsGetAuthorized(url: String, bearer: String): String? = runCatching {
    if (bearer.isBlank()) return null
    val request = Request.Builder().url(url)
        .header("User-Agent", LYRICS_AGENT)
        .header("Accept", "application/json")
        .header("Authorization", "Bearer $bearer")
        .header("Origin", "https://music.apple.com")
        .header("Referer", "https://music.apple.com/")
        .build()
    client.newCall(request).execute().use(::readNonHtmlBody)
}.getOrNull()
