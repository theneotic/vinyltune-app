package com.theneotic.vinyltune.data.remote.lyrics.providers

data class LyricsSearchResultItem(
    val id: String,
    val providerName: String,
    val trackName: String,
    val artistName: String,
    val albumName: String? = null,
    val durationSec: Int = 0,
    val isSynced: Boolean = false,
    val isWordSynced: Boolean = false,
    val lineCount: Int = 0,
    val characterCount: Int = 0,
    val preview: String = "",
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
)

interface LyricsProvider {
    val name: String
    val displayName: String
    val isEnabledByDefault: Boolean get() = true

    suspend fun getLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSec: Int = 0
    ): Result<String>

    suspend fun searchLyrics(query: String): List<LyricsSearchResultItem>
}
