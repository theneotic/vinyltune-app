package com.theneotic.vinyltune.core.database.dao

import androidx.room.*
import com.theneotic.vinyltune.core.database.entity.*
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

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongsIgnore(songs: List<SongEntity>): List<Long>

    @Query(
        """
        UPDATE songs SET
            title = :title,
            artistName = :artistName,
            albumTitle = COALESCE(:albumTitle, albumTitle),
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            coverUrl = COALESCE(:coverUrl, coverUrl),
            audioUrl = COALESCE(:audioUrl, audioUrl),
            localFilePath = COALESCE(:localFilePath, localFilePath),
            codec = COALESCE(:codec, codec),
            bitrate = COALESCE(:bitrate, bitrate),
            inLibrary = inLibrary OR :inLibrary,
            isLiked = isLiked OR :isLiked
        WHERE songId = :songId
        """
    )
    suspend fun updateSongMetadataPreservingUserState(
        songId: String,
        title: String,
        artistName: String,
        albumTitle: String?,
        durationMs: Long,
        coverUrl: String?,
        audioUrl: String?,
        localFilePath: String?,
        codec: String?,
        bitrate: Int?,
        inLibrary: Boolean,
        isLiked: Boolean,
    )

    @Transaction
    suspend fun upsertSongsPreservingUserState(songs: List<SongEntity>) {
        if (songs.isEmpty()) return
        val results = insertSongsIgnore(songs)
        songs.forEachIndexed { index, song ->
            if (results.getOrNull(index) == -1L) {
                updateSongMetadataPreservingUserState(
                    songId = song.songId,
                    title = song.title,
                    artistName = song.artistName,
                    albumTitle = song.albumTitle,
                    durationMs = song.durationMs,
                    coverUrl = song.coverUrl,
                    audioUrl = song.audioUrl,
                    localFilePath = song.localFilePath,
                    codec = song.codec,
                    bitrate = song.bitrate,
                    inLibrary = song.inLibrary,
                    isLiked = song.isLiked,
                )
            }
        }
    }

    @Query("UPDATE songs SET isLiked = :isLiked WHERE songId = :songId")
    suspend fun updateLikedStatus(songId: String, isLiked: Boolean)

    @Query("UPDATE songs SET localFilePath = :localFilePath WHERE songId = :songId")
    suspend fun updateLocalFilePath(songId: String, localFilePath: String?)

    @Query("SELECT * FROM songs WHERE localFilePath IS NOT NULL AND localFilePath != ''")
    suspend fun getOfflineSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE localFilePath IS NOT NULL AND localFilePath != ''")
    fun observeOfflineSongs(): Flow<List<SongEntity>>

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<PlaybackEventEntity>)

    @Query("SELECT * FROM playback_events ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int): List<PlaybackEventEntity>

    @Query("SELECT * FROM playback_events WHERE playedAt >= :fromTimestamp ORDER BY playedAt DESC")
    suspend fun getEventsSince(fromTimestamp: Long): List<PlaybackEventEntity>
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, createdAt DESC")
    suspend fun getPlaylists(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSongToPlaylist(crossRef: PlaylistSongCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSongsToPlaylist(crossRefs: List<PlaylistSongCrossRef>)

    @Query("SELECT s.* FROM songs s INNER JOIN playlist_songs ps ON s.songId = ps.songId WHERE ps.playlistId = :playlistId ORDER BY ps.position ASC")
    fun observePlaylistSongs(playlistId: String): Flow<List<SongEntity>>

    @Query("SELECT s.* FROM songs s INNER JOIN playlist_songs ps ON s.songId = ps.songId WHERE ps.playlistId = :playlistId ORDER BY ps.position ASC")
    suspend fun getSongsForPlaylist(playlistId: String): List<SongEntity>

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistCrossReferences(playlistId: String): List<PlaylistSongCrossRef>

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: String, songId: String)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylistSongs(playlistId: String)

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

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY downloadedAt DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY downloadedAt DESC")
    suspend fun getDownloads(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE songId = :songId LIMIT 1")
    suspend fun getDownload(songId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE songId = :songId")
    suspend fun deleteDownload(songId: String)

    @Query("UPDATE downloads SET status = :status, progress = :progress, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, localFilePath = :localFilePath WHERE songId = :songId")
    suspend fun updateProgress(songId: String, status: String, progress: Float, downloadedBytes: Long, totalBytes: Long, localFilePath: String?)
}

@Dao
interface YouTubeAccountDao {
    @Query("SELECT * FROM youtube_accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAccount(): YouTubeAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: YouTubeAccountEntity)

    @Query("DELETE FROM youtube_accounts")
    suspend fun clearAccounts()
}

@Dao
interface MusicRecognitionDao {
    @Query("SELECT * FROM music_recognitions ORDER BY recognizedAt DESC LIMIT :limit")
    suspend fun getRecentRecognitions(limit: Int): List<MusicRecognitionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecognition(rec: MusicRecognitionEntity)
}

@Dao
interface AppearanceConfigDao {
    @Query("SELECT * FROM appearance_config WHERE id = 'default' LIMIT 1")
    suspend fun getConfig(): AppearanceConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConfig(config: AppearanceConfigEntity)
}

@Dao
interface StatsDao {
    @Query("SELECT SUM(totalPlayTimeMs) FROM songs")
    suspend fun getTotalPlayTimeMs(): Long?

    @Query("SELECT COUNT(*) FROM playback_events")
    suspend fun getTotalPlaybackCount(): Int

    @Query("SELECT * FROM songs WHERE playCount > 0 ORDER BY playCount DESC LIMIT :limit")
    suspend fun getTopPlayedSongs(limit: Int): List<SongEntity>

    @Query("SELECT artistName, SUM(playCount) as totalPlays, SUM(totalPlayTimeMs) as totalTime FROM songs WHERE playCount > 0 GROUP BY artistName ORDER BY totalPlays DESC LIMIT :limit")
    suspend fun getTopArtists(limit: Int): List<ArtistStatResult>

    @Query("SELECT COUNT(DISTINCT artistName) FROM songs WHERE playCount > 0")
    suspend fun getTotalArtistsCount(): Int

    @Query("SELECT COUNT(DISTINCT albumTitle) FROM songs WHERE playCount > 0 AND albumTitle IS NOT NULL")
    suspend fun getTotalAlbumsCount(): Int

    @Query("SELECT * FROM playback_events ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int): List<PlaybackEventEntity>

    @Query("SELECT * FROM playback_events WHERE playedAt >= :sinceTimestamp ORDER BY playedAt DESC")
    suspend fun getEventsSince(sinceTimestamp: Long): List<PlaybackEventEntity>

    @Query("SELECT SUM(playTimeMs) FROM playback_events WHERE playedAt >= :sinceTimestamp")
    suspend fun getPlayTimeSince(sinceTimestamp: Long): Long?

    @Query("SELECT COUNT(*) FROM playback_events WHERE playedAt >= :sinceTimestamp")
    suspend fun getPlaybackCountSince(sinceTimestamp: Long): Int
}

data class ArtistStatResult(
    val artistName: String,
    val totalPlays: Int,
    val totalTime: Long
)
