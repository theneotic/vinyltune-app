package com.theneotic.vinylogue.domain.model

data class Track(
    val id: String,
    val title: String,
    val artistId: String? = null,
    val artistName: String,
    val albumId: String? = null,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val audioUrl: String? = null,
    val isLiked: Boolean = false,
    val inLibrary: Boolean = true,
    val playCount: Int = 0,
    val totalPlayTimeMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    val localFilePath: String? = null,
    val isExplicit: Boolean = false,
    val codec: String? = "Opus",
    val bitrate: Int? = 256,
    val bpm: Float? = null,
    val lufs: Float? = -14f
)
