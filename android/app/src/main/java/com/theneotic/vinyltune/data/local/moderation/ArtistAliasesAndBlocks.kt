package com.theneotic.vinyltune.data.local.moderation

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified local moderation & metadata customization store combining:
 * - Metrolist ArtistNameAliases (cycle-safe custom display name mapping)
 * - ArchiveTune ArtistBlockRepository (hide blocked artists across feeds/radios)
 * - Metrolist/ArchiveTune AI Slop Blocklist toggle (filter AI-generated uploads)
 */
object ContentModerationStore {
    private const val PREFS = "vinyltune_moderation"
    private const val KEY_ALIASES = "artist_aliases"
    private const val KEY_BLOCKED_ARTISTS = "blocked_artists"
    private const val KEY_AI_FILTER = "hide_ai_slop"

    private val _aliases = MutableStateFlow<Map<String, String>>(emptyMap())
    val aliases: StateFlow<Map<String, String>> = _aliases.asStateFlow()

    private val _blockedArtists = MutableStateFlow<Set<String>>(emptySet())
    val blockedArtists: StateFlow<Set<String>> = _blockedArtists.asStateFlow()

    private val _hideAiSlop = MutableStateFlow(false)
    val hideAiSlop: StateFlow<Boolean> = _hideAiSlop.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _aliases.value = runCatching {
                val obj = JSONObject(prefs.getString(KEY_ALIASES, "{}").orEmpty())
                obj.keys().asSequence().associateWith { obj.optString(it) }
            }.getOrDefault(emptyMap())
            _blockedArtists.value = runCatching {
                val arr = JSONArray(prefs.getString(KEY_BLOCKED_ARTISTS, "[]").orEmpty())
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
            }.getOrDefault(emptySet())
            _hideAiSlop.value = prefs.getBoolean(KEY_AI_FILTER, false)
            loaded = true
        }
    }

    /** Resolves an artist name through alias mappings with cycle protection. */
    fun resolveArtistName(rawName: String): String {
        val map = _aliases.value
        if (map.isEmpty()) return rawName
        var current = rawName
        val seen = HashSet<String>()
        while (seen.add(current.lowercase())) {
            val next = map[current.lowercase()] ?: break
            if (next.isBlank() || next.equals(current, ignoreCase = true)) break
            current = next
        }
        return current
    }

    fun setAlias(context: Context, originalName: String, displayName: String) {
        val key = originalName.trim().lowercase()
        if (key.isEmpty()) return
        val next = _aliases.value.toMutableMap()
        if (displayName.isBlank()) next.remove(key) else next[key] = displayName.trim()
        _aliases.value = next
        val obj = JSONObject().apply { next.forEach { (k, v) -> put(k, v) } }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ALIASES, obj.toString()).apply()
    }

    fun isArtistBlocked(artistName: String): Boolean =
        _blockedArtists.value.contains(artistName.trim().lowercase())

    fun toggleBlockedArtist(context: Context, artistName: String): Boolean {
        val key = artistName.trim().lowercase()
        if (key.isEmpty()) return false
        val next = _blockedArtists.value.toMutableSet()
        val added = if (next.contains(key)) { next.remove(key); false } else { next.add(key); true }
        _blockedArtists.value = next
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_BLOCKED_ARTISTS, JSONArray(next.toList()).toString()).apply()
        return added
    }

    fun setHideAiSlop(context: Context, enabled: Boolean) {
        _hideAiSlop.value = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AI_FILTER, enabled).apply()
    }
}
