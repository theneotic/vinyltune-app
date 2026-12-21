package com.theneotic.vinyltune.data.remote.discord

import android.content.Context
import com.theneotic.vinyltune.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Lightweight Discord Rich Presence gateway facade used by [VinyltunePlaybackService]
 * while delegating full Kizzy gateway connections to [DiscordRPC] when a token is linked.
 */
class DiscordPresenceClient {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile
    private var rpc: DiscordRPC? = null
    private var lastTitle: String? = null
    private var lastArtist: String? = null

    @Volatile
    private var lastToken: String? = null

    fun configure(context: Context, token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isBlank()) {
            rpc?.closeRPC()
            rpc = null
            lastToken = null
            return
        }
        if (rpc == null || lastToken != clean) {
            rpc?.closeRPC()
            rpc = DiscordRPC(context.applicationContext, clean)
            lastToken = clean
        }
    }

    fun updatePresence(
        title: String,
        artist: String,
        coverUrl: String? = null,
        startTimestampSec: Long = System.currentTimeMillis() / 1000L,
        songId: String = "",
        durationMs: Long = 0L,
        playbackPositionMs: Long = 0L,
        playbackSpeed: Float = 1.0f,
    ) {
        if (title.isBlank() && artist.isBlank()) return
        if (title == lastTitle && artist == lastArtist) return
        lastTitle = title
        lastArtist = artist
        Timber.d("Discord presence updated: $title - $artist (start=$startTimestampSec, art=$coverUrl)")

        val activeRpc = rpc
        val activeToken = lastToken
        if (activeRpc == null || activeToken.isNullOrBlank()) return

        val safeSpeed = if (playbackSpeed > 0.01f && playbackSpeed.isFinite()) playbackSpeed else 1.0f
        val nowMs = System.currentTimeMillis()
        val inferredPositionMs = if (playbackPositionMs > 0L) {
            playbackPositionMs
        } else if (startTimestampSec > 0L) {
            (nowMs - (startTimestampSec * 1000L)).coerceAtLeast(0L)
        } else {
            0L
        }
        val safeDurationMs = durationMs.coerceAtLeast(0L)
        val song = Song(
            videoId = songId,
            title = title,
            artist = artist,
            thumbnailUrl = coverUrl,
        )

        scope.launch {
            runCatching {
                activeRpc.updateSong(
                    song = song,
                    currentPlaybackTimeMillis = inferredPositionMs,
                    durationMillis = safeDurationMs,
                    playbackSpeed = safeSpeed,
                ).onFailure { err ->
                    Timber.w(err, "Discord presence update failed")
                }
            }.onFailure { err ->
                Timber.w(err, "Discord presence dispatch error")
            }
        }
    }

    fun clearPresence() {
        lastTitle = null
        lastArtist = null
        scope.launch {
            runCatching { rpc?.closeRPC() }
        }
    }

    fun disconnect() {
        clearPresence()
        scope.launch {
            runCatching { rpc?.closeRPC() }
            rpc = null
        }
    }
}
