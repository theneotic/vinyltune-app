package com.theneotic.vinyltune.data.remote.scrobbler

import android.content.Context
import com.theneotic.vinyltune.core.database.dao.ScrobbleDao
import com.theneotic.vinyltune.core.database.dao.SongDao
import com.theneotic.vinyltune.core.database.entity.ScrobbleQueueEntity
import com.theneotic.vinyltune.data.local.privacy.IncognitoController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

class OfflineScrobbleManager(
    private val songDao: SongDao,
    private val scrobbleDao: ScrobbleDao,
    context: Context? = null
) {
    val lastFmManager: LastFmManager? = context?.let { LastFmManager(it) }
    val listenBrainzManager: ListenBrainzManager? = context?.let { ListenBrainzManager(it) }

    private var lastScrobbledKey: String = ""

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

        val key = "$songId-$title-$artist"
        if (key == lastScrobbledKey && key.isNotBlank()) {
            return@withContext
        }

        val durationSec = (durationMs / 1000).toInt()
        val playSec = (currentPlayMs / 1000).toInt()
        if (durationSec <= 0) return@withContext

        if (playSec >= (durationSec / 2) || playSec >= 240) {
            lastScrobbledKey = key
            val scrobble = ScrobbleQueueEntity(
                songId = songId,
                trackTitle = title,
                artistName = artist,
                timestamp = System.currentTimeMillis() / 1000,
                durationSec = durationSec
            )
            scrobbleDao.enqueueScrobble(scrobble)
            flushPendingScrobbles()
        }
    }

    fun resetSession() {
        lastScrobbledKey = ""
    }

    suspend fun flushPendingScrobbles(): Int = withContext(Dispatchers.IO) {
        val pending = scrobbleDao.getPendingScrobbles(50)
        var flushedCount = 0

        for (item in pending) {
            var anyServiceConnected = false
            var allConnectedSucceeded = true

            // Dispatch to Last.fm if connected & enabled
            val durationSec = item.durationSec.takeIf { it > 0 }
            val durationMs = durationSec?.toLong()?.times(1000L)

            if (lastFmManager?.isConnected() == true && lastFmManager.isScrobbleEnabled) {
                anyServiceConnected = true
                val res = lastFmManager.scrobble(
                    artist = item.artistName,
                    track = item.trackTitle,
                    timestampSec = item.timestamp,
                    durationSec = durationSec
                )
                if (res.isFailure) {
                    allConnectedSucceeded = false
                }
            }

            // Dispatch to ListenBrainz if connected & enabled
            if (listenBrainzManager?.isConnected() == true && listenBrainzManager.isScrobbleEnabled) {
                anyServiceConnected = true
                val res = listenBrainzManager.scrobble(
                    artist = item.artistName,
                    track = item.trackTitle,
                    timestampSec = item.timestamp,
                    durationMs = durationMs
                )
                if (res.isFailure) {
                    allConnectedSucceeded = false
                }
            }

            // Only drop from offline queue once every enabled service accepts it (or none connected).
            if (allConnectedSucceeded || !anyServiceConnected) {
                scrobbleDao.removeScrobble(item)
                flushedCount++
            }
        }
        flushedCount
    }

    suspend fun getPendingScrobbles(): List<ScrobbleQueueEntity> = withContext(Dispatchers.IO) {
        scrobbleDao.getPendingScrobbles(50)
    }

    suspend fun removeScrobble(scrobble: ScrobbleQueueEntity) = withContext(Dispatchers.IO) {
        scrobbleDao.removeScrobble(scrobble)
    }
}
