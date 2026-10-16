package com.theneotic.vinylogue.data.local.playlist

import com.theneotic.vinylogue.core.database.VinylogueDatabase
import com.theneotic.vinylogue.core.database.entity.PlaylistSongCrossRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeduplicationResult(
    val duplicatesRemoved: Int,
    val uniqueRemaining: Int
)

/**
 * PlaylistDeduplicator scans user playlists for redundant identical songs
 * and automatically prunes duplicates while preserving original order.
 */
class PlaylistDeduplicator(private val database: VinylogueDatabase) {

    suspend fun deduplicatePlaylist(playlistId: String): DeduplicationResult = withContext(Dispatchers.IO) {
        val playlistDao = database.playlistDao()
        val refs = playlistDao.getPlaylistCrossReferences(playlistId)
        if (refs.isEmpty()) return@withContext DeduplicationResult(0, 0)

        val seenSongIds = mutableSetOf<String>()
        val uniqueRefs = mutableListOf<PlaylistSongCrossRef>()
        var duplicatesCount = 0

        for (ref in refs) {
            if (seenSongIds.add(ref.songId)) {
                uniqueRefs.add(ref.copy(position = uniqueRefs.size))
            } else {
                duplicatesCount++
            }
        }

        if (duplicatesCount > 0) {
            playlistDao.clearPlaylistSongs(playlistId)
            for (newRef in uniqueRefs) {
                playlistDao.addSongToPlaylist(newRef)
            }
        }

        DeduplicationResult(duplicatesCount, uniqueRefs.size)
    }
}
