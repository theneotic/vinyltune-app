package com.theneotic.vinyltune.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["title"]),
        Index(value = ["artistName"]),
        Index(value = ["isLiked"]),
        Index(value = ["inLibrary"])
    ]
)
data class SongEntity(
    @PrimaryKey val songId: String,          // Matches schema alias: songId, trackId, mediaId
    val title: String,                       // Matches schema alias: title, trackName, song
    val artistId: String? = null,                   // Matches schema alias: artistId, performerId
    val artistName: String,                  // Matches schema alias: artistName, performer
    val albumId: String? = null,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,               // Matches schema alias: duration, lengthSec, playMs
    val coverUrl: String? = null,
    val audioUrl: String? = null,
    val isLiked: Boolean = false,            // Matches schema alias: liked, is_liked, favorite
    val inLibrary: Boolean = true,           // Matches schema alias: inLibrary, saved
    val playCount: Int = 0,                  // Matches schema alias: eventCount, play_count
    val totalPlayTimeMs: Long = 0L,          // Matches schema alias: playMs, ms_played
    val lastPlayedAt: Long? = null,          // Matches schema alias: timestamp, played_at
    val localFilePath: String? = null,
    val isExplicit: Boolean = false,
    val codec: String? = null,
    val bitrate: Int? = null,
    val bpm: Float? = null
)

@Entity(
    tableName = "playback_events",
    indices = [
        Index(value = ["songId"]),
        Index(value = ["playedAt"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["songId"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PlaybackEventEntity(
    @PrimaryKey(autoGenerate = true) val eventId: Long = 0,
    val songId: String,
    val playedAt: Long = System.currentTimeMillis(), // Matches schema alias: timestamp
    val playTimeMs: Long = 0L,                      // Matches schema alias: playMs, msPlayed
    val completed: Boolean = false
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val name: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "position"],
    indices = [Index(value = ["songId"])],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["playlistId"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["songId"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PlaylistSongCrossRef(
    val playlistId: String,
    val songId: String,
    val position: Int // Matches schema alias: position, sortOrder, ordinal
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val tagId: String,
    val name: String,
    val colorHex: String? = null
)

@Entity(
    tableName = "song_tags",
    primaryKeys = ["songId", "tagId"],
    indices = [Index(value = ["tagId"])],
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["songId"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["tagId"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SongTagCrossRef(
    val songId: String,
    val tagId: String
)

@Entity(tableName = "offline_scrobble_queue")
data class ScrobbleQueueEntity(
    @PrimaryKey(autoGenerate = true) val queueId: Long = 0,
    val songId: String,
    val trackTitle: String,
    val artistName: String,
    val timestamp: Long,
    val durationSec: Int,
    val retryCount: Int = 0
)

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status"]),
        Index(value = ["downloadedAt"])
    ]
)
data class DownloadEntity(
    @PrimaryKey val songId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    val audioUrl: String,
    val localFilePath: String? = null,
    val status: String = "COMPLETED", // PENDING, DOWNLOADING, COMPLETED, FAILED, PAUSED
    val progress: Float = 1.0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "youtube_accounts")
data class YouTubeAccountEntity(
    @PrimaryKey val email: String,
    val name: String,
    val channelHandle: String? = null,
    val avatarUrl: String? = null,
    val cookie: String? = null,
    val dataSyncId: String? = null,
    val visitorData: String? = null,
    val isActive: Boolean = true,
    val lastSyncedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "music_recognitions",
    indices = [Index(value = ["recognizedAt"])]
)
data class MusicRecognitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackTitle: String,
    val artistName: String,
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    val audioUrl: String? = null,
    val recognizedAt: Long = System.currentTimeMillis(),
    val confidence: Float = 1.0f
)

@Entity(tableName = "appearance_config")
data class AppearanceConfigEntity(
    @PrimaryKey val id: String = "default",
    val dynamicThemeEnabled: Boolean = true,
    val amoledPureBlack: Boolean = true,
    val accentColor: String = "#D4AF37",
    val playerBackdropMode: String = "atmospheric_blur",
    val layoutDensity: String = "expressive"
)

@Entity(
    tableName = "daily_stats",
    indices = [Index(value = ["date"])]
)
data class DailyStatEntity(
    @PrimaryKey val date: String, // YYYY-MM-DD
    val totalPlayMs: Long = 0L,
    val trackCount: Int = 0,
    val topGenre: String? = null
)

