package com.theneotic.vinyltune.data.remote.filter

import com.theneotic.vinyltune.core.database.entity.SongEntity
import java.util.Locale

/**
 * AiMusicFilter detects and filters out automated AI-generated spam music,
 * low-effort synthetic soundscapes, and voice-cloned search results.
 */
object AiMusicFilter {

    private val suspiciousKeywords = setOf(
        "suno ai", "udio", "ai cover", "ai generated", "ai voice",
        "bot music", "ai remix", "ai vocal", "voice clone",
        "ai song", "10 hour loop", "study beats bot", "sleep frequency 432hz bot"
    )

    private val suspiciousArtistPatterns = setOf(
        "ai music", "ai artist", "suno", "udio ai", "generative audio"
    )

    fun isSpam(title: String, artist: String): Boolean {
        val lowerTitle = title.lowercase(Locale.ROOT)
        val lowerArtist = artist.lowercase(Locale.ROOT)

        if (suspiciousKeywords.any { lowerTitle.contains(it) }) {
            return true
        }

        if (suspiciousArtistPatterns.any { lowerArtist.contains(it) }) {
            return true
        }

        return false
    }

    fun filterSongs(songs: List<SongEntity>): List<SongEntity> {
        return songs.filterNot { isSpam(it.title, it.artistName) }
    }
}
