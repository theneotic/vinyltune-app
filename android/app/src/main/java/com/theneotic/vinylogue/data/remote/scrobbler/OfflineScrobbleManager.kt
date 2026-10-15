package com.theneotic.vinylogue.data.remote.scrobbler

import com.theneotic.vinylogue.core.database.dao.ScrobbleDao
import com.theneotic.vinylogue.core.database.dao.SongDao
import com.theneotic.vinylogue.core.database.entity.ScrobbleQueueEntity
import com.theneotic.vinylogue.data.local.privacy.IncognitoController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OfflineScrobbleManager(
    private val songDao: SongDao,
    private val scrobbleDao: ScrobbleDao
) {
    /**
     * Standard Scrobble Rule: Submit only when the song plays for 50% of duration or >= 240 seconds,
     * provided incognito mode is disabled.
     */
    suspend fun onTrackPlaybackProgress(
        songId: String,
        title: String,
        artist: String,
        durationMs: Long,
        currentPlayMs: Long
    ) = withContext(Dispatchers.IO) {
        if (!IncognitoController.shouldScrobble()) return@withContext

        val durationSec = (durationMs / 1000).toInt()
        val playSec = (currentPlayMs / 1000).toInt()

        if (playSec >= (durationSec / 2) || playSec >= 240) {
            val scrobble = ScrobbleQueueEntity(
                songId = songId,
                trackTitle = title,
                artistName = artist,
                timestamp = System.currentTimeMillis() / 1000,
                durationSec = durationSec
            )
            scrobbleDao.enqueueScrobble(scrobble)
        }
    }

    suspend fun getPendingScrobbles(): List<ScrobbleQueueEntity> = withContext(Dispatchers.IO) {
        scrobbleDao.getPendingScrobbles(50)
    }

    suspend fun removeScrobble(scrobble: ScrobbleQueueEntity) = withContext(Dispatchers.IO) {
        scrobbleDao.removeScrobble(scrobble)
    }
}
