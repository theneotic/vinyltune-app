package com.theneotic.vinyltune.data.remote.filter

import java.util.Locale

/**
 * Curated and user-extensible AI-generated content ("AI slop") artist & channel filter.
 * Keeps recommendations, autoplay queues, and search clean when enabled.
 */
object AiSlopBlocklist {
    private val defaultBlockedNormalized = setOf(
        "suno ai",
        "udio ai",
        "ai music generator",
        "neural beats",
        "synthetic lullabies",
    )

    private val customBlocked = LinkedHashSet<String>()

    fun addBlockedArtist(name: String) {
        val norm = normalize(name)
        if (norm.isNotEmpty()) synchronized(customBlocked) { customBlocked += norm }
    }

    fun removeBlockedArtist(name: String) {
        val norm = normalize(name)
        synchronized(customBlocked) { customBlocked -= norm }
    }

    fun isBlocked(artistName: String?, enabled: Boolean): Boolean {
        if (!enabled || artistName.isNullOrBlank()) return false
        val norm = normalize(artistName)
        if (norm in defaultBlockedNormalized) return true
        return synchronized(customBlocked) { norm in customBlocked }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).trim().replace(Regex("\\s+"), " ")
}
