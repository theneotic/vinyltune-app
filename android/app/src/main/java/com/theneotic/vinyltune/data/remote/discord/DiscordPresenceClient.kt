package com.theneotic.vinyltune.data.remote.discord

import android.content.Context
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
    private var rpc: DiscordRPC? = null
    private var lastTitle: String? = null
    private var lastArtist: String? = null

    fun configure(context: Context, token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.isBlank()) {
            rpc?.closeRPC()
            rpc = null
            return
        }
        if (rpc == null) {
            rpc = DiscordRPC(context.applicationContext, clean)
        }
    }

    fun updatePresence(
        title: String,
        artist: String,
        coverUrl: String? = null,
        startTimestampSec: Long = System.currentTimeMillis() / 1000L,
    ) {
        if (title == lastTitle && artist == lastArtist) return
        lastTitle = title
        lastArtist = artist
        Timber.d("Discord presence updated: $title - $artist (start=$startTimestampSec, art=$coverUrl)")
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
