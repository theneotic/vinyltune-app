package com.theneotic.vinyltune.data.remote.lyrics.providers

import android.content.Context
import android.content.SharedPreferences
import com.theneotic.vinyltune.data.remote.lyrics.looksLikeHtmlBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object LyricsProviderRegistry {

    private const val PREFS_NAME = "vinyltune_lyrics_providers_prefs"
    private const val KEY_ORDER = "preferred_lyrics_provider_order"
    private const val KEY_PAXSENIX_API_KEY = "paxsenix_api_key"
    private const val PROVIDER_TIMEOUT_MS = 6_000L
    private const val SEARCH_PROVIDER_TIMEOUT_MS = 7_000L

    private val syncTimestampRegex = Regex("""\[\d{1,3}:\d{2}[.:]\d{1,3}\]|\[\d{1,8},\d{1,8}\]|<tt\b|http://www\.w3\.org/ns/ttml|^\[lyrics\]""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

    val allProviders: List<LyricsProvider> = listOf(
        BetterLyricsProvider(),
        BetterLyricsPortatoProvider(),
        YouLyPlusLyricsProvider(),
        LrcLibProvider(),
        KuGouLyricsProvider(),
        MegalobizLyricsProvider(),
        SimpMusicLyricsProvider(),
        UnisonLyricsProvider(),
        PaxsenixAppleMusicLyricsProvider(),
        PaxsenixSpotifyLyricsProvider(),
        PaxsenixMusixmatchLyricsProvider()
    )

    val defaultOrder: List<String> = allProviders.map { it.name }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isProviderEnabled(context: Context, providerName: String): Boolean {
        return getPrefs(context).getBoolean("enable_$providerName", true)
    }

    fun setProviderEnabled(context: Context, providerName: String, enabled: Boolean) {
        getPrefs(context).edit().putBoolean("enable_$providerName", enabled).apply()
    }

    fun getPaxsenixApiKey(context: Context): String {
        return getPrefs(context).getString(KEY_PAXSENIX_API_KEY, "") ?: ""
    }

    fun setPaxsenixApiKey(context: Context, apiKey: String) {
        getPrefs(context).edit().putString(KEY_PAXSENIX_API_KEY, apiKey.trim()).apply()
        // Update all Paxsenix instances
        allProviders.filterIsInstance<BasePaxsenixProvider>().forEach {
            it.apiKey = apiKey.trim()
        }
    }

    fun getPreferredOrder(context: Context): List<String> {
        val saved = getPrefs(context).getString(KEY_ORDER, null) ?: return defaultOrder
        val parsed = saved.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val missing = defaultOrder.filterNot { it in parsed }
        return parsed + missing
    }

    fun savePreferredOrder(context: Context, order: List<String>) {
        getPrefs(context).edit().putString(KEY_ORDER, order.joinToString(",")).apply()
    }

    fun getOrderedActiveProviders(context: Context): List<LyricsProvider> {
        val order = getPreferredOrder(context)
        val paxKey = getPaxsenixApiKey(context)
        allProviders.filterIsInstance<BasePaxsenixProvider>().forEach { it.apiKey = paxKey }

        val providerMap = allProviders.associateBy { it.name }
        return order
            .mapNotNull { providerMap[it] }
            .filter { isProviderEnabled(context, it.name) }
    }

    private fun isPlaceholderLyrics(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        if (looksLikeHtmlBody(trimmed)) return true
        val lower = trimmed.lowercase()
        if (lower.contains("no lyrics found")) return true
        return lower == "lyrics not available" ||
            lower == "no lyrics available" ||
            lower == "not found"
    }

    private fun looksSynced(raw: String): Boolean = syncTimestampRegex.containsMatchIn(raw)

    suspend fun fetchFirstAvailableLyrics(
        context: Context,
        title: String,
        artist: String,
        album: String? = null,
        durationSec: Int = 0
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val active = getOrderedActiveProviders(context)
        var plainFallback: Pair<String, String>? = null
        for (provider in active) {
            val res = withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                try {
                    provider.getLyrics(title, artist, album, durationSec)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            if (res != null && res.isSuccess) {
                val lyrics = res.getOrNull()
                if (!lyrics.isNullOrBlank() && !looksLikeHtmlBody(lyrics) && !isPlaceholderLyrics(lyrics)) {
                    if (looksSynced(lyrics)) {
                        return@withContext Pair(provider.name, lyrics)
                    } else if (plainFallback == null) {
                        plainFallback = Pair(provider.name, lyrics)
                    }
                }
            }
        }
        plainFallback
    }

    suspend fun searchAcrossProviders(
        context: Context,
        query: String
    ): List<LyricsSearchResultItem> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val active = getOrderedActiveProviders(context)
        val deferred = active.map { provider ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(SEARCH_PROVIDER_TIMEOUT_MS) {
                    try {
                        provider.searchLyrics(query)
                            .filterNot { item ->
                                item.trackName.contains("NO LYRICS FOUND", ignoreCase = true) ||
                                    looksLikeHtmlBody(item.trackName) ||
                                    looksLikeHtmlBody(item.preview) ||
                                    looksLikeHtmlBody(item.syncedLyrics.orEmpty()) ||
                                    looksLikeHtmlBody(item.plainLyrics.orEmpty()) ||
                                    (item.syncedLyrics.isNullOrBlank() && item.plainLyrics.isNullOrBlank())
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }.orEmpty()
            }
        }
        deferred.awaitAll().flatten()
    }
}
