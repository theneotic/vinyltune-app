package com.theneotic.vinylogue.core.database.dao

import androidx.room.*
import com.theneotic.vinylogue.core.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs WHERE songId = :songId LIMIT 1")
    suspend fun getSongById(songId: String): SongEntity?

    @Query("SELECT * FROM songs WHERE inLibrary = 1 ORDER BY lastPlayedAt DESC")
    fun observeLibrarySongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE inLibrary = 1 ORDER BY lastPlayedAt DESC")
    suspend fun getLibrarySongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE isLiked = 1 ORDER BY lastPlayedAt DESC")
    fun observeLikedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isLiked = 1 ORDER BY lastPlayedAt DESC")
    suspend fun getLikedSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE title LIKE '%' || :query || '%' OR artistName LIKE '%' || :query || '%'")
    fun searchSongs(query: String): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSong(song: SongEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Query("UPDATE songs SET isLiked = :isLiked WHERE songId = :songId")
    suspend fun updateLikedStatus(songId: String, isLiked: Boolean)

    @Query("UPDATE songs SET playCount = playCount + 1, totalPlayTimeMs = totalPlayTimeMs + :playMs, lastPlayedAt = :timestamp WHERE songId = :songId")
    suspend fun recordPlayEvent(songId: String, playMs: Long, timestamp: Long)

    @Query("SELECT * FROM songs WHERE songId IN (SELECT songId FROM song_tags WHERE tagId = :tagId)")
    fun getSongsByTag(tagId: String): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY playCount DESC LIMIT :limit")
    suspend fun getTopPlayedSongs(limit: Int): List<SongEntity>

    @Delete
    suspend fun deleteSong(song: SongEntity)
}

@Dao
interface PlaybackEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: PlaybackEventEntity)

    @Query("SELECT * FROM playback_events ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int): List<PlaybackEventEntity>
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSongToPlaylist(crossRef: PlaylistSongCrossRef)

    @Query("SELECT s.* FROM songs s INNER JOIN playlist_songs ps ON s.songId = ps.songId WHERE ps.playlistId = :playlistId ORDER BY ps.position ASC")
    fun observePlaylistSongs(playlistId: String): Flow<List<SongEntity>>

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
}

@Dao
interface ScrobbleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueScrobble(scrobble: ScrobbleQueueEntity)

    @Query("SELECT * FROM offline_scrobble_queue ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPendingScrobbles(limit: Int): List<ScrobbleQueueEntity>

    @Delete
    suspend fun removeScrobble(scrobble: ScrobbleQueueEntity)
}
