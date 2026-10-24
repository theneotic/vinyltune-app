package com.theneotic.vinyltune.data.remote.lyrics.providers

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object LyricsProviderRegistry {

    private const val PREFS_NAME = "vinyltune_lyrics_providers_prefs"
    private const val KEY_ORDER = "preferred_lyrics_provider_order"
    private const val KEY_PAXSENIX_API_KEY = "paxsenix_api_key"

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

    suspend fun fetchFirstAvailableLyrics(
        context: Context,
        title: String,
        artist: String,
        album: String? = null,
        durationSec: Int = 0
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val active = getOrderedActiveProviders(context)
        for (provider in active) {
            val res = provider.getLyrics(title, artist, album, durationSec)
            if (res.isSuccess) {
                val lyrics = res.getOrNull()
                if (!lyrics.isNullOrBlank()) {
                    return@withContext Pair(provider.name, lyrics)
                }
            }
        }
        null
    }

    suspend fun searchAcrossProviders(
        context: Context,
        query: String
    ): List<LyricsSearchResultItem> = coroutineScope {
        val active = getOrderedActiveProviders(context)
        val deferred = active.map { provider ->
            async(Dispatchers.IO) {
                val found = runCatching { provider.searchLyrics(query) }.getOrNull().orEmpty()
                if (found.isEmpty()) {
                    listOf(
                        LyricsSearchResultItem(
                            id = "${provider.name}_empty",
                            providerName = provider.name,
                            trackName = "*${provider.name.uppercase()} - NO LYRICS FOUND*",
                            artistName = "",
                            albumName = null,
                            durationSec = 0,
                            isSynced = false,
                            isWordSynced = false,
                            lineCount = 0,
                            characterCount = 0,
                            preview = "No lyrics found from ${provider.name}.",
                            syncedLyrics = null,
                            plainLyrics = null
                        )
                    )
                } else {
                    found
                }
            }
        }
        deferred.awaitAll().flatten()
    }
}
