package com.theneotic.vinyltune.domain.model

data class Playlist(
    val id: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val tracks: List<Track> = emptyList()
)
